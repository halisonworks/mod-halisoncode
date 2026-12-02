package halisoncode.net;

import halisoncode.BuildArea;
import halisoncode.HalisonCode;
import halisoncode.Limits;
import halisoncode.McCompat;
import halisoncode.Permission;
import halisoncode.platform.Platform;
import halisoncode.robot.BlockIds;
import halisoncode.robot.Result;
import halisoncode.robot.RobotCommand;
import halisoncode.robot.RobotException;
import halisoncode.robot.RobotManager;
import halisoncode.robot.WorldShapes;
import com.mojang.authlib.GameProfile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The world calls of issue #512 (blocks.replace, clone, cloneFiltered and print): they change blocks with no robot,
 * as the player, under the rules of docs/robot-free-building.md.
 * <ul>
 *   <li>Decision 1: every edit goes through a FakePlayer with the player's UUID, so spawn protection, the world border,
 *   Allow, Deny and Border blocks and claim mods see the player. Liquids, which no player breaks or places by hand,
 *   are set after the same spawn protection and Allow and Deny checks.</li>
 *   <li>Decision 2: creative, or survival with free items; no items are used and nothing drops.</li>
 *   <li>Decision 3: the player's dimension, loaded chunks, within 32 blocks of the block the player stands on when the
 *   call starts; clone checks the source and the destination.</li>
 *   <li>Decision 4: one call at a time per player, in order, at most {@code queueLength} waiting; the blocks set or
 *   cleared per tick come out of {@code buildBlocksPerTick}, shared with the robots.</li>
 *   <li>Decision 5: the rights and the game mode are checked every tick; a protected block is skipped and counted.</li>
 * </ul>
 * Clone copies block states, never the contents of chests and other block entities: that would copy items.
 * Server thread only.
 */
public final class WorldBuilds {
    /** The 32-block rule of the robot, with the player as the anchor. */
    public static final int RANGE = RobotCommand.MAX_FIND_RADIUS;
    private static final Map<UUID, ArrayDeque<Build>> QUEUES = new LinkedHashMap<>();

    private WorldBuilds() {
    }

    /** One edit: set {@code state} at {@code pos}; a null state means nothing to do there. {@code exact} keeps clone's facing. */
    private record Edit(BlockPos pos, BlockState state, boolean exact) {
    }

    private static final class Build {
        final Protocol.Cmd cmd;
        final Consumer<String> out;
        final String name;
        ServerLevel level;
        Iterator<Edit> edits;
        int changed, refused;

        Build(Protocol.Cmd cmd, Consumer<String> out, String name) {
            this.cmd = cmd;
            this.out = out;
            this.name = name;
        }
    }

    /** How many players have a build running or waiting, for the robots' share of the build budget. */
    public static int active() {
        return QUEUES.size();
    }

    /** Queues a world call from {@code player}'s browser; false when {@code cmd} is not one. */
    static boolean submit(ServerPlayer player, Protocol.Cmd cmd, Consumer<String> out) throws RobotException {
        RobotCommand c = cmd.command();
        if (!c.isWorld()) return false;
        UUID owner = player.getUUID();
        if (cmd.run() != RobotManager.queue(owner).run()) throw new RobotException(Result.Code.STOPPED, "run " + cmd.run() + " is no longer active");
        Result refused = refusal(player, c);
        if (refused != null) throw new RobotException(refused.code(), refused.message());
        ArrayDeque<Build> queue = QUEUES.computeIfAbsent(owner, o -> new ArrayDeque<>());
        int max = HalisonCode.limits().queueLength();
        if (queue.size() >= max) throw new RobotException(Result.Code.RATE_LIMITED, "too many block calls waiting (" + max + ")");
        queue.add(new Build(cmd, out, player.getGameProfile().name()));
        return true;
    }

    static void playerLeft(UUID owner) {
        QUEUES.remove(owner);
    }

    static void serverStopped() {
        QUEUES.clear();
    }

    /** Runs the first build of every player, each player an equal part of what the robots left of the build budget. */
    static void tick(MinecraftServer server) {
        if (QUEUES.isEmpty()) return;
        Limits limits = HalisonCode.limits();
        int build = Math.max(0, limits.buildBlocksPerTick() - RobotManager.builtThisTick()), scan = limits.scanBlocksPerTick();
        List<UUID> owners = new ArrayList<>(QUEUES.keySet());
        for (int i = 0; i < owners.size(); i++) {
            UUID owner = owners.get(i);
            ArrayDeque<Build> queue = QUEUES.get(owner);
            int buildShare = Limits.share(build, owners.size() - i, 1), scanShare = Limits.share(scan, owners.size() - i, 1);
            int[] left = {buildShare, scanShare};
            Build b = queue.peek();
            Result done = step(server, owner, b, left);
            build -= buildShare - left[0];
            scan -= scanShare - left[1];
            if (done != null) {
                queue.poll();
                log(b, done);
                ServerRelay.reply(b.name, b.cmd, done, b.out);
            }
            if (queue.isEmpty()) QUEUES.remove(owner);
        }
        // A player who left keeps no queue (playerLeft), so every queue left here has an owner in the game or none at all.
        QUEUES.keySet().removeIf(owner -> server.getPlayerList().getPlayer(owner) == null);
    }

    // One tick of b: the answer when it ends, else null. left = the blocks it may change and the blocks it may look at.
    private static Result step(MinecraftServer server, UUID owner, Build b, int[] left) {
        if (b.cmd.run() != RobotManager.queue(owner).run()) return Result.error(Result.Code.STOPPED, "run " + b.cmd.run() + " is no longer active");
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        if (player == null || player.hasDisconnected()) return Result.error(Result.Code.STOPPED, "you left the game");
        RobotCommand c = b.cmd.command();
        Result refused = refusal(player, c);
        if (refused != null) return refused;
        if (b.edits == null) {
            try {
                start(player, b);
            } catch (RobotException e) {
                return Result.error(e.code, e.getMessage());
            }
        }
        if (McCompat.level(player) != b.level) return Result.error(Result.Code.OUT_OF_RANGE, "you left the dimension the blocks are in");
        ServerPlayer fake = null;
        while (b.edits.hasNext() && left[1] > 0 && left[0] > 0) {
            Edit edit = b.edits.next();
            left[1]--;
            if (edit.state() == null) continue;
            if (!b.level.isLoaded(edit.pos())) return Result.error(Result.Code.UNLOADED, at(edit.pos()) + " is in an unloaded chunk");
            if (b.level.getBlockState(edit.pos()) == edit.state()) continue;
            left[0]--;
            if (fake == null) fake = fakePlayer(b.level, player);
            if (apply(b.level, fake, edit)) b.changed++;
            else b.refused++;
        }
        if (b.edits.hasNext()) return null;
        return b.refused == 0 ? Result.ok(b.changed)
                : Result.ok(b.changed, b.refused + " blocks were not changed: protected (spawn protection, a claim, a Deny block or the world border), unbreakable, or with no way to place them");
    }

    // The checks of decisions 2 and 5, before the call is queued and again every tick.
    private static Result refusal(ServerPlayer player, RobotCommand c) {
        String call = call(c);
        if (!Permission.WORLD.allows(player)) return Result.error(Result.Code.NO_PERMISSION, Permission.WORLD.refusal(call));
        if (!Permission.BUILD.allows(player)) return Result.error(Result.Code.NO_PERMISSION, Permission.BUILD.refusal(call));
        GameType mode = player.gameMode.getGameModeForPlayer();
        if (mode == GameType.SPECTATOR || mode == GameType.ADVENTURE) {
            return Result.error(Result.Code.NO_PERMISSION, call + " needs creative or survival mode");
        }
        if (!Permission.FREE_ITEMS.allows(player)) {
            return Result.error(Result.Code.NO_ITEMS, "building without a robot needs free items; use your robot, or ask an operator about halisoncode:free_items");
        }
        return null;
    }

    private static String call(RobotCommand c) {
        return switch (c.op()) {
            case REPLACE -> "blocks.replace";
            case CLONE -> c.g() == RobotCommand.ANY_BLOCK ? "blocks.clone" : "blocks.cloneFiltered";
            default -> "blocks.print";
        };
    }

    // Decision 3, then the list of edits. Clone reads its whole source now, so an overlapping destination copies the
    // blocks as they were when the call started, as /clone does.
    private static void start(ServerPlayer player, Build b) throws RobotException {
        RobotCommand c = b.cmd.command();
        b.level = McCompat.level(player);
        BlockPos anchor = player.blockPosition();
        int[] box = WorldShapes.box(c);
        near(anchor, box);
        switch (c.op()) {
            case REPLACE -> {
                BlockState to = state(c.g());
                Iterator<BlockPos> scan = BlockPos.betweenClosed(box[0], box[1], box[2], box[3], box[4], box[5]).iterator();
                ServerLevel level = b.level;
                b.edits = new Iterator<>() {
                    public boolean hasNext() {
                        return scan.hasNext();
                    }

                    public Edit next() {
                        BlockPos pos = scan.next().immutable();
                        // Not loaded: the edit stops the build with UNLOADED.
                        if (!level.isLoaded(pos)) return new Edit(pos, to, false);
                        return code(level.getBlockState(pos)) == c.h() ? new Edit(pos, to, false) : new Edit(pos, null, false);
                    }
                };
            }
            case PRINT -> {
                BlockState block = state(c.g());
                List<Edit> edits = new ArrayList<>();
                for (int[] p : WorldShapes.print(c)) edits.add(new Edit(new BlockPos(p[0], p[1], p[2]), block, false));
                b.edits = edits.iterator();
            }
            default -> {
                int[] to = WorldShapes.destination(c);
                near(anchor, to);
                int mode = c.more().get(3);
                List<Edit> edits = new ArrayList<>(), clears = new ArrayList<>();
                for (BlockPos from : BlockPos.betweenClosed(box[0], box[1], box[2], box[3], box[4], box[5])) {
                    if (!b.level.isLoaded(from)) throw new RobotException(Result.Code.UNLOADED, at(from) + " is in an unloaded chunk");
                    BlockState state = b.level.getBlockState(from);
                    if (c.g() != RobotCommand.ANY_BLOCK && code(state) != c.g()) continue;
                    if (state.isAir() && c.h() == RobotCommand.CLONE_MASKED) continue;
                    BlockPos dest = new BlockPos(to[0] + from.getX() - box[0], to[1] + from.getY() - box[1], to[2] + from.getZ() - box[2]);
                    edits.add(new Edit(dest, state, true));
                    if (mode == RobotCommand.CLONE_MOVE && !inside(from, to)) clears.add(new Edit(from.immutable(), Blocks.AIR.defaultBlockState(), false));
                }
                edits.addAll(clears);
                b.edits = edits.iterator();
            }
        }
        if (HalisonCode.LOG.detailed()) HalisonCode.LOG.detail("world: {} starts {} at x={} y={} z={} to x={} y={} z={}.", b.name, call(c), box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    private static void near(BlockPos anchor, int[] box) throws RobotException {
        if (box[0] < anchor.getX() - RANGE || box[3] > anchor.getX() + RANGE || box[1] < anchor.getY() - RANGE || box[4] > anchor.getY() + RANGE
                || box[2] < anchor.getZ() - RANGE || box[5] > anchor.getZ() + RANGE) {
            throw new RobotException(Result.Code.OUT_OF_RANGE, "x=" + box[0] + " y=" + box[1] + " z=" + box[2] + " to x=" + box[3] + " y=" + box[4] + " z=" + box[5]
                    + " reaches more than " + RANGE + " blocks from where you stand");
        }
    }

    private static boolean inside(BlockPos pos, int[] box) {
        return pos.getX() >= box[0] && pos.getX() <= box[3] && pos.getY() >= box[1] && pos.getY() <= box[4] && pos.getZ() >= box[2] && pos.getZ() <= box[5];
    }

    private static int code(BlockState state) {
        return BlockIds.fromModern(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    private static BlockState state(int code) {
        return code == 0 ? Blocks.AIR.defaultBlockState() : McCompat.block(Identifier.parse(BlockIds.toModern(code))).defaultBlockState();
    }

    /**
     * The player's FakePlayer for world calls (decision 1): the player's UUID, survival rules for breaking and placing,
     * never instabuild. Fetched per tick and never kept, as the robot's.
     */
    private static ServerPlayer fakePlayer(ServerLevel level, ServerPlayer player) {
        ServerPlayer fake = Platform.INSTANCE.fakePlayer(level, new GameProfile(player.getUUID(), "HalisonCode[" + player.getGameProfile().name() + "]"));
        fake.getAbilities().instabuild = false;
        fake.getAbilities().mayBuild = true;
        fake.snapTo(player.position(), player.getYRot(), 0);
        return fake;
    }

    // One edit through the FakePlayer: break what is in the way, then place. True when the block changed.
    private static boolean apply(ServerLevel level, ServerPlayer fake, Edit edit) {
        BlockPos pos = edit.pos();
        BlockState now = level.getBlockState(pos), target = edit.state();
        if (!level.mayInteract(fake, pos)) return false;
        if (!now.isAir() && (target.isAir() || !now.canBeReplaced() || now.getBlock() instanceof LiquidBlock)) {
            if (!clear(level, fake, pos, now)) return false;
            if (target.isAir()) return true;
        }
        if (target.getBlock() instanceof LiquidBlock) {
            // No player places a liquid block by hand: the protection checks a player's placing would meet, then the block.
            if (BuildArea.refuses(fake, level, pos, target.getBlock())) return false;
            return level.setBlock(pos, target, Block.UPDATE_ALL);
        }
        if (!(target.getBlock().asItem() instanceof BlockItem)) return false;
        ItemStack stack = new ItemStack(target.getBlock().asItem());
        fake.setItemInHand(InteractionHand.MAIN_HAND, stack);
        fake.gameMode.useItemOn(fake, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        fake.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockState placed = level.getBlockState(pos);
        if (placed.getBlock() != target.getBlock()) return false;
        // Clone keeps the source's facing and other properties; the placing above already passed the protection checks.
        if (edit.exact() && placed != target) level.setBlock(pos, target, Block.UPDATE_ALL);
        return true;
    }

    // Breaks the block through the player path, then removes what it dropped (decision 2: no drops, as /fill).
    private static boolean clear(ServerLevel level, ServerPlayer fake, BlockPos pos, BlockState now) {
        if (now.getBlock() instanceof LiquidBlock) {
            if (BuildArea.refuses(fake, level, pos, null)) return false;
            return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        if (now.getDestroySpeed(level, pos) < 0) return false;
        AABB space = new AABB(pos).inflate(1);
        Set<Entity> before = Set.copyOf(level.getEntitiesOfClass(Entity.class, space, e -> e instanceof ItemEntity || e instanceof ExperienceOrb));
        boolean broken = fake.gameMode.destroyBlock(pos);
        for (Entity e : level.getEntitiesOfClass(Entity.class, space, e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) {
            if (!before.contains(e)) e.discard();
        }
        return broken;
    }

    private static String at(BlockPos pos) {
        return "x=" + pos.getX() + " y=" + pos.getY() + " z=" + pos.getZ();
    }

    private static void log(Build b, Result done) {
        if (!HalisonCode.LOG.detailed()) return;
        HalisonCode.LOG.detail("world: {} finished {}: {} blocks changed, {} not changed{}.", b.name, call(b.cmd.command()), b.changed, b.refused,
                done.ok() ? "" : ", stopped: " + done.message());
    }
}
