package halisoncode.net;

import halisoncode.platform.Platform;
import halisoncode.HalisonCode;
import halisoncode.Permission;
import halisoncode.log.Log;
import halisoncode.robot.BlockIds;
import halisoncode.robot.Positions;
import halisoncode.robot.Result;
import halisoncode.robot.RobotCamera;
import halisoncode.robot.RobotCommand;
import halisoncode.robot.RobotException;
import halisoncode.robot.RobotLinks;
import halisoncode.robot.RobotManager;
import halisoncode.robot.RobotQueue;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server end of the relay: handles protocol messages from a player's browser (through their client) for that
 * player's own robots only (a robot name is looked up among the sender's robots, never anyone else's). The payload handler runs on the server thread, as does everything here.
 * Bad messages get an {@code error} reply; the game connection is never closed.
 */
public final class ServerRelay {
    private static final Sessions SESSIONS = new Sessions(Protocol.HEARTBEAT_TIMEOUT_TICKS);

    /** Messages that wait for a later tick, for each player. */
    private static final int MAX_WAITING = 256;
    private static final Map<UUID, Inbox> INBOXES = new HashMap<>();

    private record Message(String json, Consumer<String> out) {
    }

    private static final class Inbox {
        final ArrayDeque<Message> waiting = new ArrayDeque<>();
        int handled;
    }

    private ServerRelay() {
    }

    /** A {@code halisoncode:to_server} payload from {@code player}; the loader calls this on the server thread. */
    public static void receive(ServerPlayer player, String json) {
        MinecraftServer server = player.level().getServer();
        UUID owner = player.getUUID();
        receive(player, json, reply -> send(server, owner, reply));
    }

    /** At most {@link halisoncode.Limits#messagesPerTick} a tick for each player (issue #52); the rest wait, in order. */
    public static void receive(ServerPlayer player, String json, Consumer<String> out) {
        Inbox inbox = INBOXES.computeIfAbsent(player.getUUID(), o -> new Inbox());
        if (inbox.waiting.isEmpty() && inbox.handled < HalisonCode.limits().messagesPerTick()) {
            inbox.handled++;
            handle(player, json, out);
        } else if (inbox.waiting.size() < MAX_WAITING) {
            inbox.waiting.add(new Message(json, out));
        } else {
            // The editor waits for answers, so it does not get here. Not answered: an answer costs as much as the message.
            HalisonCode.LOG.warn("limits: {}'s browser sends too many messages, so some are dropped.", Log.person(player.getGameProfile().name()));
        }
    }

    private static void tickInboxes(MinecraftServer server) {
        int max = HalisonCode.limits().messagesPerTick();
        for (UUID owner : java.util.List.copyOf(INBOXES.keySet())) {
            Inbox inbox = INBOXES.get(owner);
            ServerPlayer player = server.getPlayerList().getPlayer(owner);
            inbox.handled = 0;
            if (player == null || inbox.waiting.isEmpty()) INBOXES.remove(owner);
            else while (inbox.handled < max && !inbox.waiting.isEmpty()) {
                inbox.handled++;
                Message m = inbox.waiting.poll();
                try {
                    handle(player, m.json, m.out);
                } catch (RuntimeException e) {
                    // As the game does for a message handled when it comes: a mistake of ours must not stop the server.
                    HalisonCode.LOG.error("limits: a message that waited could not be handled.", e);
                }
            }
        }
    }

    public static void playerLeft(ServerPlayer player) {
        UUID owner = player.getUUID();
        SESSIONS.remove(owner);
        INBOXES.remove(owner);
        PlayerApi.playerLeft(owner);
        WorldBuilds.playerLeft(owner);
        PlayerEvents.ended(owner);
        RobotManager.stop(owner, "the player left the game");
    }

    public static void serverStopped() {
        SESSIONS.clear();
        INBOXES.clear();
        PlayerApi.serverStopped();
        WorldBuilds.serverStopped();
        PlayerEvents.serverStopped();
    }

    // Looks the player up by UUID on every send, so a respawned player (new ServerPlayer object) still gets replies.
    private static void send(MinecraftServer server, UUID owner, String json) {
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        if (player != null && !player.hasDisconnected()) Platform.INSTANCE.send(player, new RelayPayloads.ToClient(json));
    }

    /** Handles one message from {@code player}'s browser; {@code out} sends a reply to that browser. */
    public static void handle(ServerPlayer player, String json, Consumer<String> out) {
        UUID owner = player.getUUID();
        String name = Log.person(player.getGameProfile().name());
        long now = player.level().getServer().getTickCount();
        Long id = null;
        if (HalisonCode.LOG.detailed() && !json.contains("\"heartbeat\"")) HalisonCode.LOG.detail("server: from {}: {}", name, Protocol.describe(json));
        try {
            JsonObject msg = Protocol.parse(json);
            id = Protocol.id(msg);
            // Issue #482: while halisoncode:enabled is false nothing starts or runs; the editor is told why.
            if (!HalisonCode.enabled(player.level().getServer())) {
                if (Protocol.type(msg).equals("control")) {
                    out.accept(Protocol.control("stop", -1, HalisonCode.DISABLED));
                    return;
                }
                throw new RobotException(Result.Code.NO_PERMISSION, HalisonCode.DISABLED);
            }
            switch (Protocol.type(msg)) {
                case "control" -> control(owner, name, msg, now, out);
                case "cmd" -> {
                    Protocol.Cmd cmd = Protocol.cmd(msg);
                    SESSIONS.touch(owner, cmd.run(), now);
                    RobotLinks.Key key = new RobotLinks.Key(owner, cmd.robot());
                    if (toWorld(player, cmd, out) || ground(player, cmd, out) || blocks(player, cmd, out) || PlayerApi.submit(player, cmd, out)
                            || WorldBuilds.submit(player, cmd, out)) return;
                    // Issue #51: the rest needs a robot.
                    require(player, Permission.ROBOT);
                    if (cmd.command().isBuilding()) require(player, Permission.BUILD);
                    if (camera(player, key, cmd, out)) return;
                    RobotManager.submit(key, cmd.run(), cmd.id(), cmd.command(), result -> reply(name, cmd, result, out));
                }
                default -> throw new RobotException(Result.Code.BAD_ARGS, "unknown message type " + Protocol.type(msg));
            }
        } catch (RobotException e) {
            if (e.code != Result.Code.STOPPED) HalisonCode.LOG.info("refused: {}'s program, {}: {}", name, Protocol.describe(json), e.code);
            out.accept(Protocol.error(id, e.code, e.getMessage()));
        }
    }

    private static void require(ServerPlayer player, Permission permission) throws RobotException {
        if (!permission.allows(player)) throw new RobotException(Result.Code.NO_PERMISSION, "this server does not let you do that (permission " + permission.node() + ")");
    }

    /** The answer to one command. A refusal is logged; the message is not, it may hold the program's own words. */
    static void reply(String name, Protocol.Cmd cmd, Result result, Consumer<String> out) {
        String json = Protocol.reply(cmd.id(), result);
        if (!result.ok() && result.code() != Result.Code.STOPPED) {
            HalisonCode.LOG.info("refused: {}'s program, run {} command {} {}: {}", name, cmd.run(), cmd.id(), cmd.command().op(), result.code());
        }
        if (HalisonCode.LOG.detailed()) HalisonCode.LOG.detail("server: to {}: run {} {}", name, cmd.run(), Protocol.describe(json));
        out.accept(json);
    }

    /**
     * positions.toWorld resolves against the owner at once instead of going through the robot's queue: it needs the
     * player, not the robot, and the sim sends one command at a time, so nothing queued can come before it.
     * Feet block and horizontal facing (pitch ignored), so local positions stay on the block grid.
     */
    private static boolean toWorld(ServerPlayer player, Protocol.Cmd cmd, Consumer<String> out) throws RobotException {
        RobotCommand c = cmd.command();
        if (c.op() != RobotCommand.Op.RELATIVE_TO_WORLD && c.op() != RobotCommand.Op.LOCAL_TO_WORLD) return false;
        if (cmd.run() != RobotManager.queue(player.getUUID()).run()) throw new RobotException(Result.Code.STOPPED, "run " + cmd.run() + " is no longer active");
        BlockPos feet = player.blockPosition();
        Direction facing = player.getDirection();
        int kind = c.op() == RobotCommand.Op.LOCAL_TO_WORLD ? Positions.LOCAL : Positions.RELATIVE;
        java.util.List<Integer> world = Positions.toWorld(kind, c.a(), c.b(), c.c(), feet.getX(), feet.getY(), feet.getZ(), facing.getStepX(), facing.getStepZ());
        if (HalisonCode.LOG.detailed()) HalisonCode.LOG.detail("pos: {}'s {} position ({}, {}, {}) is {} of the player's feet block x={} y={} z={} (looking {}), which is x={} y={} z={} in the world.",
                player.getGameProfile().name(), kind == Positions.LOCAL ? "local (^)" : "relative (~)", c.a(), c.b(), c.c(), Positions.describe(kind, c.a(), c.b(), c.c()),
                feet.getX(), feet.getY(), feet.getZ(), facing.getName(), world.get(0), world.get(1), world.get(2));
        reply(player.getGameProfile().name(), cmd, Result.ok(world), out);
        return true;
    }

    /**
     * positions.groundPosition (issue #510), as MakeCode describes it: from the position down to the first solid block
     * or liquid, answered as the air block above it. A solid start first goes down to the next air block. Reads the
     * owner's dimension only, at most the world's height, and loaded chunks only.
     */
    private static boolean ground(ServerPlayer player, Protocol.Cmd cmd, Consumer<String> out) throws RobotException {
        RobotCommand c = cmd.command();
        if (c.op() != RobotCommand.Op.GROUND_POSITION) return false;
        if (cmd.run() != RobotManager.queue(player.getUUID()).run()) throw new RobotException(Result.Code.STOPPED, "run " + cmd.run() + " is no longer active");
        net.minecraft.server.level.ServerLevel level = halisoncode.McCompat.level(player);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(c.a(), Math.min(c.b(), level.getMinY() + level.getHeight() - 1), c.c());
        if (!level.isLoaded(pos)) throw new RobotException(Result.Code.UNLOADED, "x=" + c.a() + " z=" + c.c() + " is in an unloaded chunk");
        int bottom = level.getMinY();
        while (pos.getY() >= bottom && isGround(level, pos)) pos.move(Direction.DOWN);
        while (pos.getY() >= bottom && !isGround(level, pos)) pos.move(Direction.DOWN);
        if (pos.getY() < bottom) throw new RobotException(Result.Code.OUT_OF_RANGE, "there is no ground under x=" + c.a() + " z=" + c.c());
        reply(player.getGameProfile().name(), cmd, Result.ok(java.util.List.of(pos.getX(), pos.getY() + 1, pos.getZ())), out);
        return true;
    }

    /**
     * blocks.testForBlock and blockByName (issue #512): they only read a loaded block or look a name up, so they belong
     * to no permission level (docs/permission-levels.md) and are answered at once. testForBlock reads the owner's
     * dimension, loaded chunks only, and compares the block, not its state: water of any depth is water.
     */
    private static boolean blocks(ServerPlayer player, Protocol.Cmd cmd, Consumer<String> out) throws RobotException {
        RobotCommand c = cmd.command();
        if (c.op() != RobotCommand.Op.TEST_FOR_BLOCK && c.op() != RobotCommand.Op.BLOCK_BY_NAME) return false;
        if (cmd.run() != RobotManager.queue(player.getUUID()).run()) throw new RobotException(Result.Code.STOPPED, "run " + cmd.run() + " is no longer active");
        Object value;
        if (c.op() == RobotCommand.Op.BLOCK_BY_NAME) {
            int code = BlockIds.lookup(c.text());
            if (code == BlockIds.UNKNOWN) throw new RobotException(Result.Code.BAD_ARGS, "no block is called \"" + c.text() + "\"");
            value = code;
        } else {
            net.minecraft.server.level.ServerLevel level = halisoncode.McCompat.level(player);
            BlockPos pos = new BlockPos(c.b(), c.c(), c.d());
            if (!level.isLoaded(pos)) throw new RobotException(Result.Code.UNLOADED, "x=" + c.b() + " z=" + c.d() + " is in an unloaded chunk");
            value = BlockIds.fromModern(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString()) == BlockIds.withoutState(c.a());
        }
        reply(player.getGameProfile().name(), cmd, Result.ok(value), out);
        return true;
    }

    // Solid blocks and liquids count as ground (MakeCode's rule).
    private static boolean isGround(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    // agent.camera (issue #177) also needs the player, not the robot; RobotCamera applies the same rules as /robot camera.
    private static boolean camera(ServerPlayer player, RobotLinks.Key key, Protocol.Cmd cmd, Consumer<String> out) throws RobotException {
        if (cmd.command().op() != RobotCommand.Op.CAMERA) return false;
        if (cmd.run() != RobotManager.queue(player.getUUID()).run()) throw new RobotException(Result.Code.STOPPED, "run " + cmd.run() + " is no longer active");
        net.minecraft.network.chat.Component refusal = RobotCamera.set(player, RobotManager.robot(key), cmd.command().a());
        reply(player.getGameProfile().name(), cmd, refusal == null ? Result.ok(null) : Result.error(Result.Code.NO_PERMISSION, refusal.getString()), out);
        return true;
    }

    // The owner's robots share one run (issue #141): start, heartbeat and a stop without a robot are for all of them;
    // stop, pause and resume with a robot name are for that robot only (a stop then only empties its queue).
    private static void control(UUID owner, String name, JsonObject msg, long now, Consumer<String> out) throws RobotException {
        String op = Protocol.controlOp(msg);
        RobotQueue queue = RobotManager.queue(owner);
        String robot = Protocol.robot(msg);
        if (op.equals("start")) {
            PlayerEvents.ended(owner);
            long run = RobotManager.start(owner);
            RobotManager.runStarted(owner, name);
            SESSIONS.start(owner, run, now, out);
            out.accept(Protocol.control("start", run, null));
            return;
        }
        Long run = Protocol.run(msg);
        boolean current = run != null && run == queue.run();
        if (op.equals("subscribe")) {
            if (!current) throw new RobotException(Result.Code.STOPPED, "run " + run + " is no longer active");
            PlayerEvents.subscribe(owner, name, run, Protocol.subscription(msg), out);
            return;
        }
        switch (op) {
            case "stop" -> {
                // Only the run the message names: a closing old tab must not stop the run a newer one started.
                if (current && !robot.isEmpty()) {
                    RobotManager.queue(new RobotLinks.Key(owner, robot)).clear(Result.Code.STOPPED, "stopped");
                } else if (current) {
                    RobotManager.stop(owner, "the editor sent stop (Stop button, or the editor was closed)");
                    SESSIONS.remove(owner);
                    PlayerEvents.ended(owner);
                }
            }
            case "heartbeat" -> {
                if (!current || !SESSIONS.touch(owner, run, now)) {
                    out.accept(Protocol.control("stop", run == null ? -1 : run, "The robot's run was stopped in the game."));
                }
            }
            default -> { // pause, resume
                if (!current) throw new RobotException(Result.Code.STOPPED, "run " + run + " is no longer active");
                SESSIONS.touch(owner, run, now);
                for (RobotQueue q : robot.isEmpty() ? RobotManager.queues(owner) : java.util.List.of(RobotManager.queue(new RobotLinks.Key(owner, robot)))) {
                    if (op.equals("pause")) q.pause();
                    else q.resume();
                }
            }
        }
    }

    public static void tick(MinecraftServer server) {
        tickInboxes(server);
        PlayerApi.tick();
        WorldBuilds.tick(server);
        PlayerEvents.tick(server);
        for (Map.Entry<UUID, Sessions.Session> e : SESSIONS.expire(server.getTickCount())) {
            PlayerEvents.ended(e.getKey());
            if (RobotManager.queue(e.getKey()).run() == e.getValue().run) RobotManager.stop(e.getKey(), "no heartbeat from the editor (it was closed or lost contact)");
            e.getValue().out.accept(Protocol.control("stop", e.getValue().run,
                    "No heartbeat from the editor for " + Protocol.HEARTBEAT_TIMEOUT_MS / 1000 + " s, so the game stopped the robot."));
        }
    }
}
