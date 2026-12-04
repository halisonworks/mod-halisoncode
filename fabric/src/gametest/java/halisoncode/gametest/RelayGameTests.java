package halisoncode.gametest;

import halisoncode.CallRule;
import halisoncode.HalisonCode;
import halisoncode.api.Signals;
import halisoncode.McCompat;
import halisoncode.Permission;
import halisoncode.Report;
import halisoncode.log.Log;
import halisoncode.net.Protocol;
import halisoncode.net.ServerRelay;
import halisoncode.robot.BlockIds;
import halisoncode.robot.RobotCamera;
import halisoncode.robot.RobotManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Server end of the relay. Calls {@link ServerRelay#handle} directly with a mock player and collects the replies,
 * instead of real payload delivery (the mock player's connection is an embedded channel with no client).
 */
public class RelayGameTests {
    private static final BlockPos START = new BlockPos(1, 2, 1);

    private record Browser(GameTestHelper helper, ServerPlayer player, List<JsonObject> inbox) {
        void send(String json) {
            ServerRelay.handle(player, json, reply -> inbox.add(JsonParser.parseString(reply).getAsJsonObject()));
        }

        long start() {
            send("{\"v\":2,\"t\":\"control\",\"op\":\"start\"}");
            JsonObject reply = inbox.removeLast();
            helper.assertValueEqual(reply.get("op").getAsString(), "start", "start reply");
            return reply.get("run").getAsLong();
        }

        JsonObject find(String type, long id) {
            return inbox.stream().filter(m -> m.get("t").getAsString().equals(type) && m.has("id") && m.get("id").getAsLong() == id)
                    .findFirst().orElse(null);
        }

        void leave() {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    /** A mock player out of reach of other tests, with a robot at START facing south (+z). */
    private static Browser browser(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.snapTo(Vec3.atCenterOf(helper.absolutePos(START).above(100)));
        RobotManager.spawn(helper.getLevel(), player.getUUID(), Vec3.atBottomCenterOf(helper.absolutePos(START)), Direction.SOUTH);
        return new Browser(helper, player, new ArrayList<>());
    }

    private static String move(long id, long run, int blocks) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"agent.move\",\"args\":[0," + blocks + "]}";
    }

    @GameTest(maxTicks = 100)
    public void moveAnswersAfterTheMoveFinishes(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        b.send(move(1, run, 3));
        helper.assertTrue(b.find("result", 1) == null, "no result before the move ran");
        helper.succeedWhen(() -> {
            JsonObject result = b.find("result", 1);
            helper.assertTrue(result != null, "result for cmd 1");
            helper.assertTrue(result.get("value").getAsBoolean(), "move value");
            helper.assertValueEqual(RobotManager.robot(b.player().getUUID()).blockPosition(), helper.absolutePos(START.south(3)), "position");
            b.leave();
        });
    }

    @GameTest
    public void staleRunIsStopped(GameTestHelper helper) {
        Browser b = browser(helper);
        long old = b.start();
        long run = b.start();
        helper.assertTrue(run != old, "new run id");
        b.send(move(1, old, 1));
        JsonObject error = b.find("error", 1);
        helper.assertTrue(error != null, "error for the old run");
        helper.assertValueEqual(error.get("code").getAsString(), "STOPPED", "code");
        b.leave();
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void stopDropsTheQueue(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        b.send(move(1, run, 10));
        b.send(move(2, run, 10));
        helper.runAfterDelay(6, () -> {
            b.send("{\"v\":2,\"t\":\"control\",\"op\":\"stop\",\"run\":" + run + "}");
            helper.assertValueEqual(b.find("error", 1).get("code").getAsString(), "STOPPED", "cmd 1");
            helper.assertValueEqual(b.find("error", 2).get("code").getAsString(), "STOPPED", "cmd 2");
            BlockPos stoppedAt = RobotManager.robot(b.player().getUUID()).blockPosition();
            helper.runAfterDelay(20, () -> {
                helper.assertValueEqual(RobotManager.robot(b.player().getUUID()).blockPosition(), stoppedAt, "robot stays put");
                b.send(move(3, run, 1));
                helper.assertValueEqual(b.find("error", 3).get("code").getAsString(), "STOPPED", "cmd after stop");
                b.leave();
                helper.succeed();
            });
        });
    }

    // Issue #5: /robot stop typed in game during a long browser move halts the robot and answers the pending cmd.
    @GameTest(maxTicks = 100)
    public void robotStopCommandHaltsABrowserMove(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        b.send(move(1, run, 30));
        helper.runAfterDelay(6, () -> {
            helper.getLevel().getServer().getCommands().performPrefixedCommand(b.player().createCommandSourceStack(), "robot stop");
            JsonObject error = b.find("error", 1);
            helper.assertTrue(error != null, "pending move answered at once");
            helper.assertValueEqual(error.get("code").getAsString(), "STOPPED", "code");
            helper.assertValueEqual(error.get("message").getAsString(), "stopped with /robot stop", "message");
            BlockPos stoppedAt = RobotManager.robot(b.player().getUUID()).blockPosition();
            helper.assertTrue(!stoppedAt.equals(helper.absolutePos(START.south(30))), "stopped before the end");
            helper.runAfterDelay(20, () -> {
                helper.assertValueEqual(RobotManager.robot(b.player().getUUID()).blockPosition(), stoppedAt, "robot stays put");
                // The sim's next heartbeat learns the run is over.
                b.send("{\"v\":2,\"t\":\"control\",\"op\":\"heartbeat\",\"run\":" + run + "}");
                JsonObject stop = b.inbox().getLast();
                helper.assertValueEqual(stop.get("op").getAsString(), "stop", "heartbeat answer");
                b.leave();
                helper.succeed();
            });
        });
    }

    @GameTest(maxTicks = 100)
    public void pauseHoldsTheQueue(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        b.send("{\"v\":2,\"t\":\"control\",\"op\":\"pause\",\"run\":" + run + "}");
        b.send(move(1, run, 2));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(b.find("result", 1) == null, "no result while paused");
            helper.assertValueEqual(RobotManager.robot(b.player().getUUID()).blockPosition(), helper.absolutePos(START), "not moved while paused");
            b.send("{\"v\":2,\"t\":\"control\",\"op\":\"resume\",\"run\":" + run + "}");
            helper.succeedWhen(() -> {
                helper.assertTrue(b.find("result", 1) != null, "result after resume");
                b.leave();
            });
        });
    }

    // Issue #25: pos is relative to the owner's feet, posLocal also turns with the owner's facing; answered at once.
    @GameTest
    public void positionsResolveAgainstTheOwner(GameTestHelper helper) {
        Browser b = browser(helper);
        b.player().setYRot(-90); // facing east: left is north (-z)
        BlockPos feet = b.player().blockPosition();
        long run = b.start();
        b.send("{\"v\":2,\"t\":\"cmd\",\"id\":1,\"run\":" + run + ",\"op\":\"positions.toWorld\",\"args\":[1,0,0,1]}");
        b.send("{\"v\":2,\"t\":\"cmd\",\"id\":2,\"run\":" + run + ",\"op\":\"positions.toWorld\",\"args\":[2,1,2,3]}");
        helper.assertValueEqual(b.find("result", 1).get("value").toString(), "[" + feet.getX() + "," + feet.getY() + "," + (feet.getZ() + 1) + "]", "pos(0, 0, 1)");
        helper.assertValueEqual(b.find("result", 2).get("value").toString(), "[" + (feet.getX() + 3) + "," + (feet.getY() + 2) + "," + (feet.getZ() - 1) + "]", "posLocal(1, 2, 3)");
        b.send("{\"v\":2,\"t\":\"cmd\",\"id\":3,\"run\":" + (run - 1) + ",\"op\":\"positions.toWorld\",\"args\":[1,0,0,1]}");
        helper.assertValueEqual(b.find("error", 3).get("code").getAsString(), "STOPPED", "old run");
        b.leave();
        helper.succeed();
    }

    // Issue #510: groundPosition answers the air above the first solid block or liquid under the position; a start
    // inside a block goes down to the next air block first.
    @GameTest
    public void groundPositionFindsTheGroundUnderAPosition(GameTestHelper helper) {
        Browser b = browser(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 4, 1), Blocks.STONE);
        BlockPos water = helper.absolutePos(new BlockPos(2, 1, 1));
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.WATER);
        long run = b.start();
        b.send(cmd(1, run, "positions.groundPosition", "[" + floor.getX() + "," + (floor.getY() + 6) + "," + floor.getZ() + "]"));
        b.send(cmd(2, run, "positions.groundPosition", "[" + floor.getX() + "," + (floor.getY() + 3) + "," + floor.getZ() + "]"));
        b.send(cmd(3, run, "positions.groundPosition", "[" + water.getX() + "," + (water.getY() + 5) + "," + water.getZ() + "]"));
        helper.assertValueEqual(b.find("result", 1).get("value").toString(), "[" + floor.getX() + "," + (floor.getY() + 4) + "," + floor.getZ() + "]", "on the upper stone");
        helper.assertValueEqual(b.find("result", 2).get("value").toString(), "[" + floor.getX() + "," + (floor.getY() + 1) + "," + floor.getZ() + "]", "from inside the upper stone, down to the floor");
        helper.assertValueEqual(b.find("result", 3).get("value").toString(), "[" + water.getX() + "," + (water.getY() + 1) + "," + water.getZ() + "]", "water counts as ground");
        b.leave();
        helper.succeed();
    }

    // Issue #512: testForBlock compares the kind of block (water of any depth is water), and blockByName looks a name
    // up as the editor's block list or a Java id; neither needs a robot.
    @GameTest
    public void testForBlockAndBlockByNameNeedNoRobot(GameTestHelper helper) {
        Browser b = browser(helper);
        BlockPos stone = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        BlockPos water = helper.absolutePos(new BlockPos(2, 1, 1));
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3));
        long run = b.start();
        b.send(cmd(1, run, "blocks.testForBlock", "[1," + stone.getX() + "," + stone.getY() + "," + stone.getZ() + "]"));
        b.send(cmd(2, run, "blocks.testForBlock", "[20," + stone.getX() + "," + stone.getY() + "," + stone.getZ() + "]"));
        b.send(cmd(3, run, "blocks.testForBlock", "[9," + water.getX() + "," + water.getY() + "," + water.getZ() + "]"));
        b.send(cmd(4, run, "blocks.testForBlock", "[0," + stone.getX() + "," + (stone.getY() + 1) + "," + stone.getZ() + "]"));
        b.send(cmd(5, run, "blocks.blockByName", "[\"minecraft:glass\"]"));
        b.send(cmd(6, run, "blocks.blockByName", "[\"OakPlanks\"]"));
        b.send(cmd(7, run, "blocks.blockByName", "[\"nether_portal\"]"));
        b.send(cmd(8, run, "blocks.testForBlock", "[" + (5 | 9 << 16) + "," + stone.getX() + "," + stone.getY() + "," + stone.getZ() + "]"));
        helper.assertValueEqual(b.find("result", 1).get("value").getAsBoolean(), true, "stone is stone");
        helper.assertValueEqual(b.find("result", 2).get("value").getAsBoolean(), false, "stone is not glass");
        helper.assertValueEqual(b.find("result", 3).get("value").getAsBoolean(), true, "shallow water is water");
        helper.assertValueEqual(b.find("result", 4).get("value").getAsBoolean(), true, "air above the stone");
        helper.assertValueEqual(b.find("result", 5).get("value").getAsInt(), 20, "glass by its Java id");
        helper.assertValueEqual(b.find("result", 6).get("value").getAsInt(), 5, "oak planks by the editor's name");
        helper.assertValueEqual(b.find("error", 7).get("code").getAsString(), "BAD_ARGS", "no such block");
        helper.assertValueEqual(b.find("error", 8).get("code").getAsString(), "BAD_ARGS", "data value with no Java block");
        helper.assertTrue(b.find("error", 8).get("message").getAsString().contains("no Java block for id 5 with data 9"), "the refusal names the id and data");
        b.leave();
        helper.succeed();
    }

    // Issue #512: a player with no robot who may use the world level, standing at START in the given game mode.
    private static Browser worldPlayer(GameTestHelper helper, GameType mode, boolean builder) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(START)));
        if (builder) player.addTag(halisoncode.BuildArea.BUILDER_TAG);
        return new Browser(helper, player, new ArrayList<>());
    }

    private static String box(GameTestHelper helper, BlockPos from, BlockPos to) {
        BlockPos p = helper.absolutePos(from), q = helper.absolutePos(to);
        return p.getX() + "," + p.getY() + "," + p.getZ() + "," + q.getX() + "," + q.getY() + "," + q.getZ();
    }

    private static String at(GameTestHelper helper, BlockPos pos) {
        BlockPos p = helper.absolutePos(pos);
        return p.getX() + "," + p.getY() + "," + p.getZ();
    }

    // Issue #512 (docs/robot-free-building.md): replace, print, clone and cloneFiltered build as the player in creative
    // mode, with no robot and no items; clone keeps the facing; move clears the original.
    @GameTest(maxTicks = 100)
    public void worldCallsBuildWithoutARobot(GameTestHelper helper) {
        Browser b = worldPlayer(helper, GameType.CREATIVE, true);
        for (int x = 3; x <= 5; x++) helper.setBlock(new BlockPos(x, 1, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 1, 2), Blocks.DIRT);
        helper.setBlock(new BlockPos(1, 1, 5), Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, Direction.WEST));
        helper.setBlock(new BlockPos(2, 1, 5), Blocks.GOLD_BLOCK);
        long run = b.start();
        b.send(cmd(1, run, "blocks.replace", "[20,1," + box(helper, new BlockPos(3, 1, 1), new BlockPos(5, 1, 2)) + "]"));
        b.send(cmd(2, run, "blocks.print", "[\"I\",41," + at(helper, new BlockPos(1, 1, 7)) + ",1]"));
        b.send(cmd(3, run, "blocks.clone", "[" + box(helper, new BlockPos(1, 1, 5), new BlockPos(2, 1, 5)) + "," + at(helper, new BlockPos(5, 1, 5)) + ",0,0]"));
        b.send(cmd(4, run, "blocks.cloneFiltered", "[" + box(helper, new BlockPos(1, 1, 5), new BlockPos(2, 1, 5)) + "," + at(helper, new BlockPos(1, 3, 5)) + ",41,2]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 4) != null, "every call answered");
            helper.assertValueEqual(b.find("result", 1).get("value").getAsInt(), 3, "three stones replaced");
            for (int x = 3; x <= 5; x++) helper.assertBlockPresent(Blocks.GLASS, new BlockPos(x, 1, 1));
            helper.assertBlockPresent(Blocks.DIRT, new BlockPos(4, 1, 2));
            // "I" is three blocks wide and seven high: a full middle column, the bar on top and at the bottom.
            helper.assertValueEqual(b.find("result", 2).get("value").getAsInt(), 11, "the letter I");
            for (int y = 1; y <= 7; y++) helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(2, y, 7));
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(1, 7, 7));
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(3, 1, 7));
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(1, 4, 7));
            helper.assertValueEqual(helper.getBlockState(new BlockPos(5, 1, 5)).getValue(net.minecraft.world.level.block.StairBlock.FACING), Direction.WEST, "clone keeps the facing");
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(6, 1, 5));
            // cloneFiltered with move: only the gold went up, and its original is gone; the stairs stay.
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(2, 3, 5));
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(1, 3, 5));
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(2, 1, 5));
            helper.assertBlockPresent(Blocks.OAK_STAIRS, new BlockPos(1, 1, 5));
            helper.assertTrue(RobotManager.robot(b.player().getUUID()) == null, "no robot was needed");
            b.leave();
        });
    }

    // Issue #512, decision 2: survival needs free items (here by permission) and leaves no drops; adventure and
    // spectator are refused, and so is a player the world_calls rule (builders) does not allow.
    @GameTest(maxTicks = 100)
    public void worldCallsFollowGameModeAndLevel(GameTestHelper helper) {
        Browser survival = worldPlayer(helper, GameType.SURVIVAL, true);
        PermissionOverrides.set(survival.player().getUUID(), Permission.FREE_ITEMS, false);
        Browser free = worldPlayer(helper, GameType.SURVIVAL, true);
        PermissionOverrides.set(free.player().getUUID(), Permission.FREE_ITEMS, true);
        Browser adventure = worldPlayer(helper, GameType.ADVENTURE, true);
        Browser plain = worldPlayer(helper, GameType.CREATIVE, false);
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        String stone = "[0,1," + box(helper, new BlockPos(3, 1, 3), new BlockPos(3, 1, 3)) + "]";
        survival.send(cmd(1, survival.start(), "blocks.replace", stone));
        adventure.send(cmd(1, adventure.start(), "blocks.replace", stone));
        plain.send(cmd(1, plain.start(), "blocks.replace", stone));
        free.send(cmd(1, free.start(), "blocks.replace", stone));
        helper.assertValueEqual(errorCode(survival, 1), "NO_ITEMS", "survival without free items");
        helper.assertTrue(survival.find("error", 1).get("message").getAsString().contains("halisoncode:free_items"), "says what to ask for");
        helper.assertValueEqual(errorCode(adventure, 1), "NO_PERMISSION", "adventure");
        helper.assertValueEqual(errorCode(plain, 1), "NO_PERMISSION", "not a builder");
        helper.assertValueEqual(plain.find("error", 1).get("message").getAsString(),
                "blocks.replace needs the level world: ask an operator, or see /gamerule halisoncode:world_calls", "the refusal names the level");
        helper.succeedWhen(() -> {
            helper.assertTrue(free.find("result", 1) != null, "survival with free items");
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 1, 3));
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(3, 1, 3))).inflate(2)).isEmpty(), "no drops");
            for (Browser b : List.of(survival, free, adventure, plain)) {
                PermissionOverrides.clear(b.player().getUUID());
                b.leave();
            }
        });
    }

    // Issue #512, decisions 3 to 5: too far from the player or too big is refused before anything changes; a block in
    // a Deny column is skipped and counted; a player who loses the level gets the waiting call refused at its tick.
    @GameTest(maxTicks = 100)
    public void worldCallsKeepToRangeAndProtection(GameTestHelper helper) {
        Browser b = worldPlayer(helper, GameType.CREATIVE, false);
        PermissionOverrides.set(b.player().getUUID(), Permission.WORLD, true);
        helper.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 1, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 0, 3), HalisonCode.DENY.get());
        long run = b.start();
        b.send(cmd(1, run, "blocks.replace", "[20,1," + box(helper, new BlockPos(3, 1, 3), new BlockPos(4, 1, 3)) + "]"));
        b.send(cmd(2, run, "blocks.replace", "[20,1," + box(helper, new BlockPos(3, 1, 40), new BlockPos(3, 1, 40)) + "]"));
        b.send(cmd(3, run, "blocks.replace", "[20,1," + box(helper, new BlockPos(-20, 1, -20), new BlockPos(20, 30, 20)) + "]"));
        b.send(cmd(4, run, "blocks.print", "[\"I\",41," + at(helper, new BlockPos(1, 1, 7)) + ",1]"));
        helper.assertValueEqual(errorCode(b, 3), "OUT_OF_RANGE", "more than 32768 blocks");
        // Once the far call is refused, the print is next in the queue: take the level away before its tick.
        helper.onEachTick(() -> {
            if (b.find("error", 2) != null) PermissionOverrides.set(b.player().getUUID(), Permission.WORLD, false);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null, "the replace answered");
            helper.assertValueEqual(b.find("result", 1).get("value").getAsInt(), 1, "one block changed");
            helper.assertTrue(b.find("result", 1).get("message").getAsString().startsWith("1 blocks were not changed"), "one refused and counted");
            helper.assertBlockPresent(Blocks.GLASS, new BlockPos(3, 1, 3));
            helper.assertBlockPresent(Blocks.STONE, new BlockPos(4, 1, 3));
            helper.assertValueEqual(errorCode(b, 2), "OUT_OF_RANGE", "33 blocks or more from the player");
            helper.assertValueEqual(errorCode(b, 4), "NO_PERMISSION", "the level was taken away");
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(2, 1, 7));
            PermissionOverrides.clear(b.player().getUUID());
            b.leave();
        });
    }

    // Issue #391, test matrix: two players building at once both finish, and together they never change more than
    // buildBlocksPerTick blocks in a tick. Each box is above the structure and larger than one tick's budget.
    @GameTest(maxTicks = 200)
    public void twoPlayersBuildingShareTheBudget(GameTestHelper helper) {
        Browser one = worldPlayer(helper, GameType.CREATIVE, true), two = worldPlayer(helper, GameType.CREATIVE, true);
        BlockPos a = new BlockPos(0, 10, 0), b = new BlockPos(7, 14, 7), c = new BlockPos(0, 15, 0), d = new BlockPos(7, 19, 7);
        one.send(cmd(1, one.start(), "blocks.replace", "[20,0," + box(helper, a, b) + "]"));
        two.send(cmd(1, two.start(), "blocks.replace", "[20,0," + box(helper, c, d) + "]"));
        int[] last = {0};
        helper.onEachTick(() -> {
            int now = count(helper, a, b, Blocks.GLASS) + count(helper, c, d, Blocks.GLASS);
            helper.assertTrue(now - last[0] <= HalisonCode.limits().buildBlocksPerTick(), "at most the budget in a tick: " + (now - last[0]));
            last[0] = now;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(one.find("result", 1) != null && two.find("result", 1) != null, "both answered");
            helper.assertValueEqual(one.find("result", 1).get("value").getAsInt(), 320, "the first box");
            helper.assertValueEqual(two.find("result", 1).get("value").getAsInt(), 320, "the second box");
            one.leave();
            two.leave();
        });
    }

    // Issue #391, test matrix: a player who leaves during a build stops it; nothing more changes after that tick.
    @GameTest(maxTicks = 100)
    public void worldBuildStopsWhenThePlayerLeaves(GameTestHelper helper) {
        Browser b = worldPlayer(helper, GameType.CREATIVE, true);
        BlockPos from = new BlockPos(0, 10, 0), to = new BlockPos(7, 19, 7);
        b.send(cmd(1, b.start(), "blocks.replace", "[20,0," + box(helper, from, to) + "]"));
        int[] left = {-1};
        helper.onEachTick(() -> {
            if (left[0] < 0 && count(helper, from, to, Blocks.GLASS) > 0) {
                b.leave();
                left[0] = count(helper, from, to, Blocks.GLASS);
            }
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(left[0] > 0 && left[0] < 640, "the build had started and not finished: " + left[0]);
            helper.assertValueEqual(count(helper, from, to, Blocks.GLASS), left[0], "nothing built after the player left");
            helper.assertTrue(b.find("result", 1) == null, "no result for a build that stopped");
            helper.succeed();
        });
    }

    // Issue #391, test matrix: spawn protection refuses a player without op, as for the robot (SpawnProtectionMixin).
    @GameTest(maxTicks = 100)
    public void worldCallsKeepToSpawnProtection(GameTestHelper helper) {
        Browser b = worldPlayer(helper, GameType.CREATIVE, true);
        BlockPos open = new BlockPos(3, 1, 3), spawn = new BlockPos(4, 1, 3);
        helper.setBlock(open, Blocks.STONE);
        helper.setBlock(spawn, Blocks.STONE);
        RobotGameTests.SPAWN_PROTECTED.add(helper.absolutePos(spawn));
        b.send(cmd(1, b.start(), "blocks.replace", "[20,1," + box(helper, open, spawn) + "]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null, "the replace answered");
            helper.assertValueEqual(b.find("result", 1).get("value").getAsInt(), 1, "only the open block changed");
            helper.assertTrue(b.find("result", 1).get("message").getAsString().startsWith("1 blocks were not changed"), "the protected one counted");
            helper.assertBlockPresent(Blocks.GLASS, open);
            helper.assertBlockPresent(Blocks.STONE, spawn);
            RobotGameTests.SPAWN_PROTECTED.remove(helper.absolutePos(spawn));
            b.leave();
        });
    }

    // Issue #362: the gallery example "Gold hunt without a robot" (target/docs/examples/gold-hunt.md) against the game,
    // with no robot spawned: the replace puts the gold block down, breaking it is an event for the program, say
    // answers, and a robot call fails at once with a message that says how to get a robot.
    @GameTest(maxTicks = 100)
    public void robotFreeProgramRunsWithoutARobot(GameTestHelper helper) {
        Browser b = worldPlayer(helper, GameType.CREATIVE, true);
        BlockPos spot = START.south(3);
        long run = b.start();
        subscribe(b, run, ",\"chat\":[\"gold\"],\"broken\":[41]");
        b.send(cmd(1, run, "blocks.replace", "[41,0," + box(helper, spot, spot) + "]"));
        b.send(cmd(2, run, "player.say", "[\"Break the gold block in front of you\"]"));
        b.send(cmd(3, run, "agent.move", "[0,1]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 2) != null, "say answered");
            helper.assertTrue(b.find("error", 3) != null, "the robot call is refused");
            helper.assertValueEqual(b.find("error", 3).get("code").getAsString(), "UNLOADED", "code");
            helper.assertTrue(b.find("error", 3).get("message").getAsString().contains("/robot spawn"), "says how to get a robot");
            helper.assertTrue(b.find("result", 1) != null && b.find("result", 1).get("value").getAsInt() == 1, "the gold block is placed");
            if (events(b).isEmpty()) {
                helper.assertBlockPresent(Blocks.GOLD_BLOCK, spot);
                b.player().gameMode.destroyBlock(helper.absolutePos(spot));
            }
            helper.assertBlockPresent(Blocks.AIR, spot);
            helper.assertValueEqual(events(b).stream().map(JsonObject::toString).toList(),
                    List.of("{\"v\":2,\"t\":\"event\",\"name\":\"blockBroken\",\"args\":[41]}"), "the break is an event");
            helper.assertTrue(RobotManager.robot(b.player().getUUID()) == null, "no robot was needed");
            b.leave();
        });
    }

    // Issue #29: a modern block builds without a robot, tests true and is a break event by its code; a wall torch is a torch.
    @GameTest(maxTicks = 200)
    public void modernBlocksWorkByTheirCode(GameTestHelper helper) {
        Browser b = worldPlayer(helper, GameType.CREATIVE, true);
        int cherry = BlockIds.byName("CHERRY_PLANKS");
        BlockPos spot = START.south(3), torch = START.east(2);
        helper.setBlock(torch.east(), Blocks.STONE);
        helper.setBlock(torch, Blocks.WALL_TORCH.defaultBlockState().setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, Direction.WEST));
        BlockPos at = helper.absolutePos(spot), lit = helper.absolutePos(torch);
        long run = b.start();
        subscribe(b, run, ",\"broken\":[" + cherry + "]");
        b.send(cmd(1, run, "blocks.replace", "[" + cherry + ",0," + box(helper, spot, spot) + "]"));
        b.send(cmd(3, run, "blocks.testForBlock", "[50," + lit.getX() + "," + lit.getY() + "," + lit.getZ() + "]"));
        boolean[] tested = {false};
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null && b.find("result", 1).get("value").getAsInt() == 1, "cherry planks placed");
            // The build answers when its last block is done; test for the block after that.
            if (!tested[0]) {
                tested[0] = true;
                b.send(cmd(2, run, "blocks.testForBlock", "[" + cherry + "," + at.getX() + "," + at.getY() + "," + at.getZ() + "]"));
            }
            helper.assertTrue(b.find("result", 2) != null && b.find("result", 2).get("value").getAsBoolean(), "test for cherry planks");
            helper.assertTrue(b.find("result", 3) != null && b.find("result", 3).get("value").getAsBoolean(), "a wall torch is a torch");
            if (events(b).isEmpty()) {
                helper.assertBlockPresent(Blocks.CHERRY_PLANKS, spot);
                b.player().gameMode.destroyBlock(at);
            }
            helper.assertValueEqual(events(b).stream().map(JsonObject::toString).toList(),
                    List.of("{\"v\":2,\"t\":\"event\",\"name\":\"blockBroken\",\"args\":[" + cherry + "]}"), "the break is an event");
            b.leave();
        });
    }

    private static int count(GameTestHelper helper, BlockPos from, BlockPos to, net.minecraft.world.level.block.Block block) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(from, to)) if (helper.getBlockState(p).is(block)) n++;
        return n;
    }

    // Issue #512: blocks.repeater, comparator and lever make codes with a state; the robot's fill and the calls without
    // a robot place them in that state. A wall lever is clicked onto the block it hangs on.
    @GameTest(maxTicks = 100)
    public void redstoneValuesArePlacedInTheirState(GameTestHelper helper) {
        Browser b = browser(helper);
        b.player().setGameMode(GameType.CREATIVE);
        BlockPos repeater = START.east(2), lever = START.east(2).south(2), comparator = START.east(4);
        helper.setBlock(repeater.below(), Blocks.STONE);
        helper.setBlock(lever.north(), Blocks.STONE);
        helper.setBlock(comparator.below(), Blocks.STONE);
        long run = b.start();
        // east (1) with delay 2; on a side facing south (3); north (0) in subtract mode (4)
        int repeaterCode = 93 | (1 | 1 << 2) << 16, leverCode = 69 | 3 << 16, comparatorCode = 149 | 4 << 16;
        b.send(cmd(1, run, "blocks.fill", "[" + repeaterCode + "," + box(helper, repeater, repeater) + ",0]"));
        b.send(cmd(2, run, "blocks.fill", "[" + leverCode + "," + box(helper, lever, lever) + ",0]"));
        Browser w = worldPlayer(helper, GameType.CREATIVE, true);
        w.send(cmd(1, w.start(), "blocks.replace", "[" + comparatorCode + ",0," + box(helper, comparator, comparator) + "]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 2) != null && w.find("result", 1) != null, "all placed");
            var r = helper.getBlockState(repeater);
            helper.assertValueEqual(r.getBlock(), Blocks.REPEATER, "a repeater");
            helper.assertValueEqual(r.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING), Direction.WEST, "facing its input, so the signal goes east");
            helper.assertValueEqual(r.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DELAY), 2, "delay");
            var l = helper.getBlockState(lever);
            helper.assertValueEqual(l.getBlock(), Blocks.LEVER, "a lever");
            helper.assertValueEqual(l.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE),
                    net.minecraft.world.level.block.state.properties.AttachFace.WALL, "on the wall");
            helper.assertValueEqual(l.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING), Direction.SOUTH, "facing south");
            var c = helper.getBlockState(comparator);
            helper.assertValueEqual(c.getBlock(), Blocks.COMPARATOR, "a comparator");
            helper.assertValueEqual(c.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING), Direction.SOUTH, "facing its input");
            helper.assertValueEqual(c.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.MODE_COMPARATOR),
                    net.minecraft.world.level.block.state.properties.ComparatorMode.SUBTRACT, "subtract");
            b.leave();
            w.leave();
        });
    }

    @GameTest
    public void badMessagesGetErrorsAndKeepThePlayer(GameTestHelper helper) {
        Browser b = browser(helper);
        b.send("not json");
        b.send("{\"v\":1,\"t\":\"cmd\",\"id\":5}");
        b.send("{\"v\":2,\"t\":\"cmd\",\"id\":6,\"run\":1,\"op\":\"agent.fly\",\"args\":[]}");
        helper.assertValueEqual(b.inbox().get(0).get("code").getAsString(), "BAD_ARGS", "not json");
        helper.assertValueEqual(b.inbox().get(1).get("code").getAsString(), "VERSION", "version");
        helper.assertValueEqual(b.find("error", 6).get("code").getAsString(), "BAD_ARGS", "unknown op");
        helper.assertTrue(!b.player().hasDisconnected(), "player still connected");
        b.leave();
        helper.succeed();
    }

    @GameTest(maxTicks = Protocol.HEARTBEAT_TIMEOUT_TICKS + 60)
    public void missingHeartbeatStopsTheRun(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        helper.succeedWhen(() -> {
            JsonObject stop = b.inbox().stream().filter(m -> m.get("t").getAsString().equals("control")).findFirst().orElse(null);
            helper.assertTrue(stop != null, "control stop after the timeout");
            helper.assertValueEqual(stop.get("op").getAsString(), "stop", "op");
            helper.assertValueEqual(stop.get("run").getAsLong(), run, "run");
            helper.assertTrue(RobotManager.queue(b.player().getUUID()).run() != run, "run ended");
            b.leave();
        });
    }

    // Issue #177: agent.camera is answered at once with the /robot camera rules; refused with NO_PERMISSION when off.
    // The rule is changed and put back within this one call, so camera tests running at the same time never see it.
    @GameTest
    public void cameraFromProgram(GameTestHelper helper) {
        Browser b = browser(helper);
        b.player().setChunkTrackingView(ChunkTrackingView.of(b.player().chunkPosition(), 2));
        var server = helper.getLevel().getServer();
        long run = b.start();
        try {
            GameTestCompat.setCamera(server, RobotCamera.Mode.off);
            b.send(camera(1, run, RobotCamera.FOLLOW));
        } finally {
            GameTestCompat.setCamera(server, RobotCamera.Mode.owner);
        }
        helper.assertValueEqual(b.find("error", 1).get("code").getAsString(), "NO_PERMISSION", "rule off");
        helper.assertTrue(RobotCamera.viewing(b.player()) == null, "no view when refused");
        b.send(camera(2, run, RobotCamera.FOLLOW));
        helper.assertTrue(b.find("result", 2) != null, "owner allowed");
        helper.assertTrue(RobotCamera.following(b.player()), "following");
        b.send(camera(3, run, RobotCamera.OFF));
        helper.assertTrue(b.find("result", 3) != null, "off answered");
        helper.assertTrue(RobotCamera.viewing(b.player()) == null, "off");
        b.leave();
        helper.succeed();
    }

    // The error code for a command, or "none" yet, so a check inside succeedWhen fails softly and is tried again.
    private static String errorCode(Browser b, long id) {
        JsonObject error = b.find("error", id);
        return error == null ? "none" : error.get("code").getAsString();
    }

    private static String player(long id, long run, String op, String args) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"player." + op + "\",\"args\":" + args + "}";
    }

    // Issue #26: the player calls answer about the owner, one per tick, without needing the robot.
    @GameTest
    public void playerCallsAnswerAboutTheOwner(GameTestHelper helper) {
        Browser b = browser(helper);
        b.player().setYRot(-90); // east
        BlockPos feet = b.player().blockPosition();
        long run = b.start();
        b.send(player(1, run, "position", "[]"));
        b.send(player(2, run, "getOrientation", "[]"));
        b.send(player(3, run, "name", "[]"));
        b.send(player(4, run, "say", "[\"Hi §cthere\"]"));
        b.send(player(5, run - 1, "name", "[]"));
        helper.assertValueEqual(errorCode(b, 5), "STOPPED", "old run");
        helper.assertTrue(b.find("result", 1) == null, "answered on the tick, not at once");
        helper.succeedWhen(() -> {
            for (int id = 1; id <= 4; id++) helper.assertTrue(b.find("result", id) != null, "result " + id);
            helper.assertValueEqual(b.find("result", 1).get("value").toString(), "[" + feet.getX() + "," + feet.getY() + "," + feet.getZ() + "]", "position");
            helper.assertValueEqual(b.find("result", 2).get("value").getAsDouble(), -90.0, "orientation");
            helper.assertValueEqual(b.find("result", 3).get("value").getAsString(), b.player().getGameProfile().name(), "name");
            b.leave();
        });
    }

    // Issue #22: north is -180 only, also when the decimal rounds up to 180.
    @GameTest
    public void playerOrientationIsMinus180AtNorth(GameTestHelper helper) {
        Browser b = browser(helper);
        b.player().setYRot(179.97f);
        b.send(player(1, b.start(), "getOrientation", "[]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null, "result");
            helper.assertValueEqual(b.find("result", 1).get("value").getAsDouble(), -180.0, "orientation");
            b.leave();
        });
    }

    // Issue #26: more than a robot queue's worth of waiting player calls is refused, as a full robot queue is.
    @GameTest
    public void playerCallsAreCapped(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        for (int i = 1; i <= 17; i++) b.send(player(i, run, "name", "[]"));
        helper.assertValueEqual(errorCode(b, 17), "RATE_LIMITED", "17th call");
        b.leave();
        helper.succeed();
    }

    // Issue #26: a player who is neither the singleplayer host nor an operator may not be teleported by their program.
    @GameTest
    public void playerTeleportNeedsOperator(GameTestHelper helper) {
        Browser b = browser(helper);
        BlockPos before = b.player().blockPosition();
        BlockPos to = helper.absolutePos(START.above(3));
        long run = b.start();
        b.send(player(1, run, "teleport", "[" + to.getX() + "," + to.getY() + "," + to.getZ() + "]"));
        helper.succeedWhen(() -> {
            helper.assertValueEqual(errorCode(b, 1), "NO_PERMISSION", "not an op");
            helper.assertValueEqual(b.player().blockPosition(), before, "not moved");
            b.leave();
        });
    }

    private static String cmd(long id, long run, String op, String args) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"" + op + "\",\"args\":" + args + "}";
    }

    // A fill of one block, east of the robot at START.
    private static String fillOne(GameTestHelper helper, long id, long run) {
        BlockPos p = helper.absolutePos(START.east());
        String at = p.getX() + "," + p.getY() + "," + p.getZ();
        return cmd(id, run, "blocks.fill", "[1," + at + "," + at + ",0]");
    }

    private static boolean maySeeRobotCommand(Browser b) {
        return b.helper().getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("robot").canUse(b.player().createCommandSourceStack());
    }

    // Issue #52: a player's browser has so many messages handled each tick; the rest wait in order, and what is too much
    // even for that is dropped.
    @GameTest(maxTicks = 100)
    public void messagesOverTheLimitWait(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        int max = HalisonCode.limits().messagesPerTick(), kept = max + 256;
        for (int i = 1; i <= kept + 10; i++) ServerRelay.receive(b.player(), cmd(i, run, "positions.toWorld", "[1,0,0,0]"), reply -> b.inbox().add(JsonParser.parseString(reply).getAsJsonObject()));
        helper.assertValueEqual(b.inbox().size(), max, "answered at once");
        helper.succeedWhen(() -> {
            helper.assertTrue(b.inbox().size() >= kept, "all answered: " + b.inbox().size());
            helper.assertValueEqual(b.inbox().size(), kept, "the last ten dropped");
            for (int i = 0; i < kept; i++) helper.assertValueEqual(b.inbox().get(i).get("id").getAsLong(), i + 1L, "in order");
            b.leave();
        });
    }

    // Issue #51: what the server's permission mod refuses. The calls that need no robot still work.
    @GameTest(maxTicks = 100)
    public void permissionModRefusesRobots(GameTestHelper helper) {
        Browser b = browser(helper);
        helper.assertTrue(maySeeRobotCommand(b), "/robot by default");
        PermissionOverrides.set(b.player().getUUID(), Permission.ROBOT, false);
        helper.assertTrue(!maySeeRobotCommand(b), "/robot is refused");
        long run = b.start();
        b.send(move(1, run, 1));
        b.send(cmd(2, run, "agent.camera", "[0]"));
        b.send(player(3, run, "name", "[]"));
        helper.assertValueEqual(errorCode(b, 1), "NO_PERMISSION", "agent.move");
        helper.assertTrue(b.find("error", 1).get("message").getAsString().contains("halisoncode.robot"), "the message names the permission");
        helper.assertValueEqual(errorCode(b, 2), "NO_PERMISSION", "agent.camera");
        PermissionOverrides.set(b.player().getUUID(), Permission.ROBOT, true);
        helper.assertTrue(maySeeRobotCommand(b), "/robot is allowed again");
        b.send(move(4, run, 1));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 3) != null, "player.name");
            helper.assertTrue(b.find("result", 4) != null, "agent.move when allowed again");
            PermissionOverrides.clear(b.player().getUUID());
            b.leave();
        });
    }

    // Issue #51: building is a permission of its own; the robot's other calls are not touched by it.
    @GameTest(maxTicks = 100)
    public void permissionModRefusesBuilding(GameTestHelper helper) {
        Browser b = browser(helper);
        PermissionOverrides.set(b.player().getUUID(), Permission.BUILD, false);
        long run = b.start();
        b.send(fillOne(helper, 1, run));
        helper.assertValueEqual(errorCode(b, 1), "NO_PERMISSION", "blocks.fill");
        b.send(move(2, run, 1));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 2) != null, "agent.move");
            helper.assertBlockPresent(Blocks.AIR, START.east());
            PermissionOverrides.clear(b.player().getUUID());
            b.leave();
        });
    }

    // Issue #51: items free by permission in survival, and refused in creative mode.
    @GameTest(maxTicks = 100)
    public void permissionModDecidesFreeItems(GameTestHelper helper) {
        Browser allowed = browser(helper);
        allowed.player().setGameMode(GameType.SURVIVAL);
        PermissionOverrides.set(allowed.player().getUUID(), Permission.FREE_ITEMS, true);
        long run = allowed.start();
        allowed.send(cmd(1, run, "agent.setItem", "[1,5,1]"));
        allowed.send(fillOne(helper, 2, run));
        Browser refused = new Browser(helper, helper.makeMockServerPlayerInLevel(), new ArrayList<>());
        refused.player().setGameMode(GameType.CREATIVE);
        refused.player().snapTo(Vec3.atCenterOf(helper.absolutePos(START).above(100)));
        RobotManager.spawn(helper.getLevel(), refused.player().getUUID(), Vec3.atBottomCenterOf(helper.absolutePos(START.south(4))), Direction.SOUTH);
        PermissionOverrides.set(refused.player().getUUID(), Permission.FREE_ITEMS, false);
        refused.send(cmd(3, refused.start(), "agent.setItem", "[1,5,1]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(allowed.find("result", 1) != null, "setItem in survival");
            helper.assertTrue(allowed.find("result", 2) != null, "blocks.fill in survival");
            helper.assertBlockPresent(Blocks.STONE, START.east());
            helper.assertValueEqual(RobotManager.robot(allowed.player().getUUID()).inventory().getItem(0).getCount(), 5, "the stone came free");
            helper.assertValueEqual(errorCode(refused, 3), "NO_PERMISSION", "setItem in creative mode");
            for (Browser b : List.of(allowed, refused)) {
                PermissionOverrides.clear(b.player().getUUID());
                b.leave();
            }
        });
    }

    // Issue #51: teleport by permission without operator rights, and refused for an operator.
    @GameTest(maxTicks = 100)
    public void permissionModDecidesTeleport(GameTestHelper helper) {
        Browser b = browser(helper);
        BlockPos to = helper.absolutePos(START.above(3));
        String args = "[" + to.getX() + "," + to.getY() + "," + to.getZ() + "]";
        PermissionOverrides.set(b.player().getUUID(), Permission.TELEPORT, true);
        long run = b.start();
        b.send(player(1, run, "teleport", args));
        Browser op = new Browser(helper, helper.makeMockServerPlayerInLevel(), new ArrayList<>());
        GameTestCompat.op(op.player());
        PermissionOverrides.set(op.player().getUUID(), Permission.TELEPORT, false);
        op.send(player(2, op.start(), "teleport", args));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null, "teleport answered");
            helper.assertValueEqual(b.player().blockPosition(), to, "teleported");
            helper.assertValueEqual(errorCode(op, 2), "NO_PERMISSION", "refused for an operator");
            GameTestCompat.deop(op.player());
            for (Browser each : List.of(b, op)) {
                PermissionOverrides.clear(each.player().getUUID());
                each.leave();
            }
        });
    }

    // Issue #507: each call level follows its game rule; off refuses even what a permission mod allows.
    @GameTest
    public void callLevelsFollowTheirGameRules(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer plain = helper.makeMockServerPlayerInLevel();
        ServerPlayer builder = helper.makeMockServerPlayerInLevel();
        builder.addTag(halisoncode.BuildArea.BUILDER_TAG);
        ServerPlayer op = helper.makeMockServerPlayerInLevel();
        GameTestCompat.op(op);
        Map<Permission, String> rules = Map.of(Permission.WORLD, "world_calls", Permission.ENTITIES, "entity_calls",
                Permission.GAME, "game_calls", Permission.COMMANDS, "command_calls");
        Map<Permission, CallRule> defaults = Map.of(Permission.WORLD, CallRule.builders, Permission.ENTITIES, CallRule.ops,
                Permission.GAME, CallRule.ops, Permission.COMMANDS, CallRule.off);
        try {
            helper.assertTrue(Permission.PLAYER.allows(plain), "the player level is for everybody");
            for (Permission level : rules.keySet()) {
                helper.assertValueEqual(rule(server, level), defaults.get(level), rules.get(level) + " default");
                for (CallRule value : CallRule.values()) {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule halisoncode:" + rules.get(level) + " " + value);
                    helper.assertValueEqual(rule(server, level), value, rules.get(level) + " set to " + value);
                    String what = level.path() + " at " + value;
                    helper.assertValueEqual(level.allows(plain), value == CallRule.everybody, what + ", a player");
                    helper.assertValueEqual(level.allows(builder), value == CallRule.everybody || value == CallRule.builders, what + ", a builder");
                    helper.assertValueEqual(level.allows(op), value != CallRule.off, what + ", an operator");
                    PermissionOverrides.set(plain.getUUID(), level, true);
                    PermissionOverrides.set(op.getUUID(), level, false);
                    helper.assertValueEqual(level.allows(plain), value != CallRule.off, what + ", a player the permission mod allows");
                    helper.assertTrue(!level.allows(op), what + ", an operator the permission mod refuses");
                    PermissionOverrides.clear(plain.getUUID());
                    PermissionOverrides.clear(op.getUUID());
                }
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule halisoncode:" + rules.get(level) + " " + defaults.get(level));
            }
            helper.assertValueEqual(Permission.ENTITIES.refusal("mobs.spawn"),
                    "mobs.spawn needs the level entities: ask an operator, or see /gamerule halisoncode:entity_calls", "refusal");
        } finally {
            GameTestCompat.deop(op);
            PermissionOverrides.clear(plain.getUUID());
            PermissionOverrides.clear(op.getUUID());
        }
        helper.succeed();
    }

    private static CallRule rule(MinecraftServer server, Permission level) {
        return switch (level) {
            case WORLD -> halisoncode.HalisonCode.worldCalls(server);
            case ENTITIES -> halisoncode.HalisonCode.entityCalls(server);
            case GAME -> halisoncode.HalisonCode.gameCalls(server);
            default -> halisoncode.HalisonCode.commandCalls(server);
        };
    }

    // Issue #26: an operator is teleported to the middle of the block; outside the build height is refused.
    @GameTest
    public void playerTeleportForAnOperator(GameTestHelper helper) {
        Browser b = browser(helper);
        GameTestCompat.op(b.player());
        BlockPos to = helper.absolutePos(START.above(3));
        int tooHigh = 20000; // above every build height
        long run = b.start();
        b.send(player(1, run, "teleport", "[" + to.getX() + "," + to.getY() + "," + to.getZ() + "]"));
        b.send(player(2, run, "teleport", "[" + to.getX() + "," + tooHigh + "," + to.getZ() + "]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null, "teleport answered");
            helper.assertValueEqual(b.player().blockPosition(), to, "teleported");
            helper.assertValueEqual(errorCode(b, 2), "OUT_OF_RANGE", "above the build height");
            helper.assertValueEqual(b.player().blockPosition(), to, "not moved by the refused call");
            GameTestCompat.deop(b.player());
            b.leave();
        });
    }

    private static void command(GameTestHelper helper, String command) {
        var server = helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static String gameplay(long id, long run, String op) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"gameplay." + op + "\",\"args\":[]}";
    }

    // Issue #87: the time and the weather of the owner's dimension, set with /time and /weather and read back. One test,
    // so nothing else changes them meanwhile; both are put back at the end. Issue #89: the day start event is checked
    // here too, so this stays the only test that changes the time: 1234 to 23000 is no new day, 23000 to 100 is one.
    @GameTest(maxTicks = 200)
    public void timeOfDayAndRainAreRead(GameTestHelper helper) {
        Browser b = browser(helper);
        long before = McCompat.dayTime(helper.getLevel());
        command(helper, "time set 1234");
        command(helper, "weather clear");
        long run = b.start();
        subscribe(b, run, ",\"dayStart\":true");
        b.send(gameplay(1, run, "timeOfDay"));
        b.send(gameplay(2, run, "isRaining"));
        command(helper, "weather rain");
        helper.runAfterDelay(5, () -> command(helper, "time set 23000"));
        helper.runAfterDelay(8, () -> command(helper, "time set 100"));
        // The rain level rises by 0.01 a tick and counts as rain from 0.2.
        helper.runAfterDelay(40, () -> b.send(gameplay(3, run, "isRaining")));
        helper.succeedWhen(() -> {
            for (int id = 1; id <= 3; id++) helper.assertTrue(b.find("result", id) != null, "result " + id);
            helper.assertValueEqual(events(b).stream().map(e -> e.get("name").getAsString()).toList(), List.of("dayStart"), "one day start");
            long time = b.find("result", 1).get("value").getAsLong();
            // The daylight cycle may run in the test server, so a few ticks may have passed.
            helper.assertTrue(time >= 1234 && time < 1234 + 20, "time of day " + time);
            helper.assertValueEqual(b.find("result", 2).get("value").getAsBoolean(), false, "clear");
            helper.assertValueEqual(b.find("result", 3).get("value").getAsBoolean(), true, "rain");
            command(helper, "weather clear");
            command(helper, "time set " + Math.floorMod(before, 24000L));
            b.leave();
        });
    }

    // ---- Issue #27: chat and death events

    // Every chat line that was broadcast, as "<sender uuid> <text>": CHAT_MESSAGE fires only for lines not held back.
    private static final Set<String> BROADCAST = ConcurrentHashMap.newKeySet();

    static {
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> BROADCAST.add(sender.getUUID() + " " + message.signedContent()));
    }

    // A chat line typed by `player`, through the PlayerList call the game's chat handler makes (and Fabric's event).
    private static void chat(ServerPlayer player, String text) {
        player.level().getServer().getPlayerList().broadcastChatMessage(PlayerChatMessage.unsigned(player.getUUID(), text), player, ChatType.bind(ChatType.CHAT, player));
    }

    private static boolean broadcast(ServerPlayer player, String text) {
        return BROADCAST.contains(player.getUUID() + " " + text);
    }

    private static void subscribe(Browser b, long run, String fields) {
        b.send("{\"v\":2,\"t\":\"control\",\"op\":\"subscribe\",\"run\":" + run + fields + "}");
    }

    private static List<JsonObject> events(Browser b) {
        return b.inbox().stream().filter(m -> m.get("t").getAsString().equals("event")).toList();
    }

    @GameTest
    public void chatLineForTheProgramIsHeldBack(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"chat\":[\"jump\"]");
        chat(b.player(), "jump 3 x -2 9");
        chat(b.player(), "hello jump 4");
        helper.assertTrue(!broadcast(b.player(), "jump 3 x -2 9"), "matching line held back");
        helper.assertTrue(broadcast(b.player(), "hello jump 4"), "other line broadcast");
        helper.assertTrue(events(b).isEmpty(), "events wait for the tick");
        helper.succeedWhen(() -> {
            helper.assertValueEqual(events(b).size(), 1, "one event");
            helper.assertValueEqual(events(b).getFirst().toString(), "{\"v\":2,\"t\":\"event\",\"name\":\"chat\",\"args\":[\"jump\",3.0,0.0,-2.0]}", "event");
            b.leave();
        });
    }

    // Only the sender's own program hears a line: a program listening for every line ("*") and for its owner's death
    // gets nothing when another player chats or dies.
    @GameTest
    public void anotherPlayersChatNeverReachesTheProgram(GameTestHelper helper) {
        Browser b = browser(helper);
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        long run = b.start();
        subscribe(b, run, ",\"chat\":[\"*\"],\"died\":true");
        chat(other, "jump 5");
        other.die(other.damageSources().genericKill());
        helper.assertTrue(broadcast(other, "jump 5"), "other player's line broadcast");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(events(b).isEmpty(), "no event: " + events(b));
            helper.getLevel().getServer().getPlayerList().remove(other);
            b.leave();
            helper.succeed();
        });
    }

    // Stop from the editor or /robot stop: the subscriptions are gone at once and chat is broadcast again; /robot stop
    // also tells the editor on the next tick, since a program with only handlers has no command waiting.
    @GameTest
    public void subscriptionsEndWithTheRun(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"chat\":[\"jump\"]");
        helper.getLevel().getServer().getCommands().performPrefixedCommand(b.player().createCommandSourceStack(), "robot stop");
        chat(b.player(), "jump 1");
        helper.assertTrue(broadcast(b.player(), "jump 1"), "broadcast after /robot stop");
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(b.inbox().stream().anyMatch(m -> m.get("t").getAsString().equals("control") && m.get("op").getAsString().equals("stop")
                    && m.get("run").getAsLong() == run), "editor told about /robot stop");
            long second = b.start();
            subscribe(b, second, ",\"chat\":[\"jump\"]");
            b.send("{\"v\":2,\"t\":\"control\",\"op\":\"stop\",\"run\":" + second + "}");
            chat(b.player(), "jump 2");
            helper.assertTrue(broadcast(b.player(), "jump 2"), "broadcast after Stop");
            subscribe(b, second, ",\"chat\":[\"jump\"]");
            helper.assertValueEqual(b.inbox().getLast().get("code").getAsString(), "STOPPED", "subscribe for an ended run");
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(events(b).isEmpty(), "no events");
                b.leave();
                helper.succeed();
            });
        });
    }

    @GameTest
    public void deathEventForTheOwner(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"died\":true");
        b.player().die(b.player().damageSources().genericKill());
        helper.succeedWhen(() -> {
            helper.assertValueEqual(events(b).size(), 1, "one event");
            helper.assertValueEqual(events(b).getFirst().get("name").getAsString(), "playerDied", "name");
            b.leave();
        });
    }

    // /halisoncode chat needs no operator rights; without a listening program, or for another word, nothing happens.
    @GameTest
    public void halisonCodeChatCommand(GameTestHelper helper) {
        Browser b = browser(helper);
        var commands = helper.getLevel().getServer().getCommands();
        commands.performPrefixedCommand(b.player().createCommandSourceStack(), "halisoncode chat jump 4");
        long run = b.start();
        subscribe(b, run, ",\"chat\":[\"jump\"]");
        commands.performPrefixedCommand(b.player().createCommandSourceStack(), "halisoncode chat hop 4");
        commands.performPrefixedCommand(b.player().createCommandSourceStack(), "halisoncode chat jump 7 8");
        helper.succeedWhen(() -> {
            helper.assertValueEqual(events(b).size(), 1, "one event");
            helper.assertValueEqual(events(b).getFirst().get("args").toString(), "[\"jump\",7.0,8.0,0.0]", "args");
            b.leave();
        });
    }

    // At most 16 events wait for one player; the rest are dropped, and their lines are still held back.
    @GameTest(maxTicks = 60)
    public void waitingEventsAreCapped(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"chat\":[\"n\"]");
        for (int i = 1; i <= 20; i++) chat(b.player(), "n " + i);
        helper.assertTrue(!broadcast(b.player(), "n 20"), "held back");
        helper.runAfterDelay(30, () -> {
            helper.assertValueEqual(events(b).size(), 16, "events");
            helper.assertValueEqual(events(b).getLast().get("args").getAsJsonArray().get(1).getAsDouble(), 16.0, "last kept");
            b.leave();
            helper.succeed();
        });
    }

    // ---- Issue #89: block broken and redstone events (the day start is in timeOfDayAndRainAreRead)

    private static final int STONE = 1;

    // Only the owner's own break of a block the program listens for: another player's stone and the owner's dirt give nothing.
    @GameTest
    public void blockBrokenByTheOwnerOnly(GameTestHelper helper) {
        Browser b = browser(helper);
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        helper.setBlock(START.east(2), Blocks.STONE);
        helper.setBlock(START.east(3), Blocks.STONE);
        helper.setBlock(START.east(4), Blocks.DIRT);
        long run = b.start();
        subscribe(b, run, ",\"broken\":[" + STONE + "]");
        other.gameMode.destroyBlock(helper.absolutePos(START.east(2)));
        b.player().gameMode.destroyBlock(helper.absolutePos(START.east(3)));
        b.player().gameMode.destroyBlock(helper.absolutePos(START.east(4)));
        helper.runAfterDelay(5, () -> {
            helper.assertBlockPresent(Blocks.AIR, START.east(2));
            helper.assertBlockPresent(Blocks.AIR, START.east(4));
            helper.assertValueEqual(events(b).stream().map(JsonObject::toString).toList(),
                    List.of("{\"v\":2,\"t\":\"event\",\"name\":\"blockBroken\",\"args\":[" + STONE + "]}"), "events");
            helper.getLevel().getServer().getPlayerList().remove(other);
            b.leave();
            helper.succeed();
        });
    }

    // The robot breaks blocks through a FakePlayer with its owner's UUID: that is never the owner's break.
    @GameTest(maxTicks = 100)
    public void robotsOwnBreakIsNoEvent(GameTestHelper helper) {
        Browser b = browser(helper);
        helper.setBlock(START.south(), Blocks.STONE);
        long run = b.start();
        subscribe(b, run, ",\"broken\":[" + STONE + "]");
        b.send("{\"v\":2,\"t\":\"cmd\",\"id\":1,\"run\":" + run + ",\"op\":\"agent.destroy\",\"args\":[0]}");
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 1) != null, "destroy answered");
            helper.assertBlockPresent(Blocks.AIR, START.south());
            helper.assertTrue(events(b).isEmpty(), "no event: " + events(b));
            b.leave();
        });
    }

    // Twenty breaks in one tick: 16 events wait and the rest are dropped, as for chat.
    @GameTest(maxTicks = 60)
    public void blockBrokenEventsAreCapped(GameTestHelper helper) {
        Browser b = browser(helper);
        List<BlockPos> stones = new ArrayList<>();
        for (int x = 0; x < 5; x++) for (int y = 2; y < 6; y++) stones.add(new BlockPos(x, y, 5));
        stones.forEach(p -> helper.setBlock(p, Blocks.STONE));
        long run = b.start();
        subscribe(b, run, ",\"broken\":[" + STONE + "]");
        stones.forEach(p -> b.player().gameMode.destroyBlock(helper.absolutePos(p)));
        helper.runAfterDelay(30, () -> {
            helper.assertValueEqual(events(b).size(), 16, "events");
            b.leave();
            helper.succeed();
        });
    }

    // One event each time the robot's block goes from no signal to a signal, none while the signal stays.
    @GameTest(maxTicks = 60)
    public void redstoneAtTheRobotOncePerRisingEdge(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"redstone\":true");
        helper.runAfterDelay(2, () -> helper.setBlock(START.east(), Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(8, () -> {
            helper.assertValueEqual(events(b).size(), 1, "first signal");
            helper.setBlock(START.east(), Blocks.AIR);
        });
        helper.runAfterDelay(12, () -> helper.setBlock(START.east(), Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(events(b).stream().map(e -> e.get("name").getAsString()).toList(), List.of("redstonePowered", "redstonePowered"), "events");
            b.leave();
            helper.succeed();
        });
    }

    // /robot stop ends these subscriptions too: a break and a signal afterwards give nothing.
    @GameTest
    public void blockAndRedstoneEndWithTheRun(GameTestHelper helper) {
        Browser b = browser(helper);
        helper.setBlock(START.east(3), Blocks.STONE);
        long run = b.start();
        subscribe(b, run, ",\"broken\":[" + STONE + "],\"redstone\":true");
        helper.getLevel().getServer().getCommands().performPrefixedCommand(b.player().createCommandSourceStack(), "robot stop");
        b.player().gameMode.destroyBlock(helper.absolutePos(START.east(3)));
        helper.setBlock(START.east(), Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(5, () -> {
            helper.assertBlockPresent(Blocks.AIR, START.east(3));
            helper.assertTrue(events(b).isEmpty(), "no events: " + events(b));
            b.leave();
            helper.succeed();
        });
    }

    // ---- Issue #249: signals

    private static String send(long id, long run, String name) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"signals.send\",\"args\":[\"" + name + "\"]}";
    }

    // A post from another thread reaches only the named player's run, and only for a name it listens for. Another
    // player listening for the same name gets nothing.
    @GameTest
    public void signalReachesOnlyTheNamedPlayersListeningRun(GameTestHelper helper) {
        Browser b = browser(helper);
        Browser other = new Browser(helper, helper.makeMockServerPlayerInLevel(), new ArrayList<>());
        long run = b.start();
        subscribe(b, run, ",\"signals\":[\"qr-forest\"]");
        subscribe(other, other.start(), ",\"signals\":[\"qr-forest\"]");
        Thread bridge = new Thread(() -> {
            Signals.post(b.player().getUUID(), "qr-forest", 3);
            Signals.post(b.player().getUUID(), "qr-lake", 4);
        });
        bridge.start();
        try {
            bridge.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        helper.assertTrue(events(b).isEmpty(), "delivered on the tick");
        helper.runAfterDelay(5, () -> {
            helper.assertValueEqual(events(b).stream().map(JsonObject::toString).toList(),
                    List.of("{\"v\":2,\"t\":\"event\",\"name\":\"signal\",\"args\":[\"qr-forest\",3.0]}"), "events");
            helper.assertTrue(events(other).isEmpty(), "nothing for the other player: " + events(other));
            other.leave();
            b.leave();
            helper.succeed();
        });
    }

    // /robot stop ends the subscription: a signal afterwards gives nothing, and neither does one for a player who is not here.
    @GameTest
    public void signalsEndWithTheRun(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"signals\":[\"qr\"]");
        helper.getLevel().getServer().getCommands().performPrefixedCommand(b.player().createCommandSourceStack(), "robot stop");
        Signals.post(b.player().getUUID(), "qr", 1);
        Signals.post(java.util.UUID.randomUUID(), "qr", 1);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(events(b).isEmpty(), "no events: " + events(b));
            b.leave();
            helper.succeed();
        });
    }

    // Twenty signals in one tick: 16 wait in the shared event queue and the rest are dropped.
    @GameTest(maxTicks = 60)
    public void signalEventsAreCapped(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        subscribe(b, run, ",\"signals\":[\"n\"]");
        for (int i = 1; i <= 20; i++) Signals.post(b.player().getUUID(), "n", i);
        helper.runAfterDelay(30, () -> {
            helper.assertValueEqual(events(b).size(), 16, "events");
            helper.assertValueEqual(events(b).getLast().get("args").getAsJsonArray().get(1).getAsDouble(), 16.0, "last kept");
            b.leave();
            helper.succeed();
        });
    }

    // /halisoncode signal: operators only; it answers how many programs it reached, 0 for a player with no listening program.
    @GameTest
    public void halisonCodeSignalCommand(GameTestHelper helper) {
        Browser b = browser(helper);
        ServerPlayer idle = helper.makeMockServerPlayerInLevel();
        var server = helper.getLevel().getServer();
        // An operator's command run as the player, so @s is them (a mock player's name is not unique).
        var op = server.createCommandSourceStack().withSuppressedOutput().withEntity(b.player());
        long run = b.start();
        subscribe(b, run, ",\"signals\":[\"qr\"]");
        helper.assertValueEqual(execute(helper, "halisoncode signal @s qr 2.5", op), 1, "reached");
        helper.assertValueEqual(execute(helper, "halisoncode signal @s door", op), 0, "a name it does not listen for");
        helper.assertValueEqual(execute(helper, "halisoncode signal @s qr", op.withEntity(idle)), 0, "no listening program");
        helper.assertValueEqual(execute(helper, "halisoncode signal @s \"two words\"", op), -1, "a bad name is a wrong argument: an error, no result");
        helper.assertValueEqual(execute(helper, "halisoncode signal @s qr 9", b.player().createCommandSourceStack()), -1, "not for a player without operator rights");
        helper.succeedWhen(() -> {
            helper.assertValueEqual(events(b).stream().map(e -> e.get("args").toString()).toList(), List.of("[\"qr\",2.5]"), "events");
            server.getPlayerList().remove(idle);
            b.leave();
        });
    }

    // Issue #279: with extended logging one command can be followed by its run and id, without the program's words; the
    // report has the versions and rules and not the player's name. Other tests log too, so each line is looked for
    // right after it was written. The only test that switches extended logging.
    @GameTest
    public void extendedLoggingFollowsACommandAndTheReportHasIt(GameTestHelper helper) throws IOException {
        Browser b = browser(helper);
        var server = helper.getLevel().getServer();
        var op = server.createCommandSourceStack().withSuppressedOutput();
        long run = b.start();
        long before = Log.written();
        b.send(turn(1, run));
        helper.assertValueEqual(Log.written(), before, "a command is quiet while extended logging is off");
        helper.assertValueEqual(execute(helper, "halisoncode server log on 5", b.player().createCommandSourceStack()), -1, "not for a player without operator rights");
        helper.assertValueEqual(execute(helper, "halisoncode server log on 5", op), 1, "log on");
        helper.assertTrue(Log.extended(), "extended logging is on");
        b.send("{\"v\":2,\"t\":\"cmd\",\"id\":7,\"run\":" + run + ",\"op\":\"agent.say\",\"args\":[\"my secret words\"]}");
        String step = "run " + run + " command 7";
        logged(helper, "server: from (player): " + step + " agent.say [(text of 15)]");
        List<JsonObject> answers = new ArrayList<>();
        ServerRelay.handle(b.player(), turn(8, run), reply -> {
            logged(helper, "robot: (player)'s default robot starts TURN (run " + run + " command 8)");
            logged(helper, "server: to (player): run " + run + " command 8 result");
            answers.add(JsonParser.parseString(reply).getAsJsonObject());
        });
        ServerRelay.handle(b.player(), move(9, run, 1000), reply -> { });
        logged(helper, "refused: (player)'s program, run " + run + " command 9 agent.move [0, 1000]: OUT_OF_RANGE");
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 7) != null && answers.size() == 1, "answers");
            helper.assertValueEqual(execute(helper, "halisoncode server report", op), 1, "report");
            String report;
            try {
                report = Files.readString(server.getServerDirectory().resolve(Report.FILE));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            for (String line : List.of("Halison Code: ", "Minecraft: ", "Fabric Loader: ", "Java: ", "Operating system: ", "Game rules: free_items ", ", pause_on_lost_focus ", "Extended logging: on")) {
                helper.assertTrue(report.contains(line), line + " in the report");
            }
            helper.assertTrue(!report.contains("secret words") && !report.contains(b.player().getGameProfile().name()), "no words or names in the report");
            helper.assertValueEqual(execute(helper, "halisoncode server log off", op), 1, "log off");
            helper.assertTrue(!Log.extended(), "extended logging is off");
            b.leave();
        });
    }

    private static String turn(long id, long run) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"agent.turn\",\"args\":[2]}";
    }

    private static void logged(GameTestHelper helper, String line) {
        helper.assertTrue(Log.report().stream().anyMatch(l -> l.contains(line)), line + " in the log");
    }

    // The command's result, or -1 when it is refused before it runs (unknown to the source, or a syntax error).
    private static int execute(GameTestHelper helper, String command, net.minecraft.commands.CommandSourceStack source) {
        try {
            return helper.getLevel().getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            return -1;
        }
    }

    // signals.send with no mod taking the name answers false with a message. Other tests may add listeners meanwhile,
    // so only "no mod took it" is certain here.
    @GameTest
    public void signalSendWithNoListenerAnswersFalse(GameTestHelper helper) {
        Browser b = browser(helper);
        long run = b.start();
        b.send(send(1, run, "lamp-red"));
        b.send(send(2, run, "two words"));
        helper.assertValueEqual(errorCode(b, 2), "BAD_ARGS", "bad name");
        helper.succeedWhen(() -> {
            JsonObject result = b.find("result", 1);
            helper.assertTrue(result != null, "answered");
            helper.assertTrue(!result.get("value").getAsBoolean() && result.has("message"), "false with a message: " + result);
            b.leave();
        });
    }

    // A listener hears the name and the player only, once; the same name again within a second is not sent.
    @GameTest(maxTicks = 100)
    public void signalSendReachesAListenerOncePerSecond(GameTestHelper helper) {
        Browser b = browser(helper);
        List<String> heard = new ArrayList<>();
        Runnable remove = Signals.onSent((player, name) -> {
            if (!player.equals(b.player().getUUID())) return false;
            heard.add(name);
            return name.startsWith("lamp");
        });
        long run = b.start();
        b.send(send(1, run, "lamp-red"));
        b.send(send(2, run, "lamp-red"));
        b.send(send(3, run, "lamp-blue"));
        b.send(send(4, run, "door"));
        helper.runAfterDelay(30, () -> b.send(send(5, run, "lamp-red")));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 5) != null, "all answered");
            List<Boolean> values = new ArrayList<>();
            for (int id = 1; id <= 5; id++) values.add(b.find("result", id).get("value").getAsBoolean());
            helper.assertValueEqual(values, List.of(true, false, true, false, true), "answers");
            helper.assertTrue(b.find("result", 2).get("message").getAsString().contains("less than a second"), "rate limit message");
            helper.assertValueEqual(heard, List.of("lamp-red", "lamp-blue", "door", "lamp-red"), "heard");
            remove.run();
            b.leave();
        });
    }

    // A listener that throws is contained: the call answers false, the tick goes on, and the run keeps working.
    @GameTest
    public void aThrowingSignalListenerBreaksNothing(GameTestHelper helper) {
        Browser b = browser(helper);
        Runnable remove = Signals.onSent((player, name) -> {
            if (player.equals(b.player().getUUID())) throw new IllegalStateException("a broken listener, on purpose in a GameTest");
            return false;
        });
        long run = b.start();
        b.send(send(1, run, "lamp"));
        b.send(send(2, run, "lamp-2"));
        b.send(player(3, run, "name", "[]"));
        helper.succeedWhen(() -> {
            helper.assertTrue(b.find("result", 3) != null, "the next call answered");
            helper.assertTrue(!b.find("result", 1).get("value").getAsBoolean() && !b.find("result", 2).get("value").getAsBoolean(), "false");
            remove.run();
            b.leave();
        });
    }

    private static String camera(long id, long run, int mode) {
        return "{\"v\":2,\"t\":\"cmd\",\"id\":" + id + ",\"run\":" + run + ",\"op\":\"agent.camera\",\"args\":[" + mode + "]}";
    }
}
