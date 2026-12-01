package halisoncode.gametest;

import halisoncode.HalisonCode;
import halisoncode.robot.RobotLinks;
import halisoncode.robot.RobotManager;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Pictures for the project's gallery (Modrinth): staged scenes in a flat world, taken at 1920 x 1080 with the HUD hidden.
 * Runs only when the system property halisoncode.gallery (or HALISONCODE_GALLERY) names an output folder.
 */
public class GalleryClientGameTest implements FabricClientGameTest {
    private static final int W = 1920, H = 1080;

    private ClientGameTestContext context;
    private TestSingleplayerContext world;
    private TestServerContext server;
    private UUID owner;
    private int g; // the first air block above the flat ground
    private Path out;

    @Override
    public void runTest(ClientGameTestContext context) {
        String dir = System.getProperty("halisoncode.gallery", System.getenv("HALISONCODE_GALLERY"));
        if (dir == null || dir.isBlank()) return;
        this.context = context;
        this.out = Path.of(dir);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            this.world = world;
            this.server = world.getServer();
            world.getConnection().waitForChunksRender();
            owner = context.computeOnClient(mc -> mc.player.getUUID());
            g = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
            server.runOnServer(s -> s.getGameRules().set(HalisonCode.MAX_ROBOTS.get(), 10, s));
            run("gamemode spectator @a");
            run("time set 6000");
            run("weather clear");
            context.runOnClient(mc -> {
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });

            styles(0);
            farm(300);
            building(600);
            trees(900);
            mining(1200);
            dome(1500);
            bridge(1800);
            colors(2100);
            pen(2400);
            classroom(2700);
            torches(3000);
        }
    }

    // Three robots side by side, one of each style.
    private void styles(int x) {
        go(x);
        ground(x, 0, 14);
        tree(x - 7, -6, "oak");
        tree(x + 8, -9, "birch");
        flowers(x, 0, 6);
        robot("Workshop", "workshop", x - 2, 0, Direction.SOUTH);
        robot("Industrial", "industrial", x, 0, Direction.SOUTH);
        robot("Mint", "mint", x + 2, 0, Direction.SOUTH);
        shootAt("gallery-1-styles", x + 0.5, g + 0.75, 4.6, x + 0.5, g + 0.5, 0.5);
    }

    // A wheat field: one robot harvests the ripe rows, the other replants behind it.
    private void farm(int x) {
        go(x);
        ground(x, 0, 16);
        run(String.format("fill %d %d %d %d %d %d farmland[moisture=7]", x - 5, g - 1, -8, x + 5, g - 1, 0));
        run(String.format("fill %d %d %d %d %d %d water", x - 5, g - 1, -4, x + 5, g - 1, -4));
        run(String.format("fill %d %d %d %d %d %d wheat[age=7]", x - 5, g, -8, x + 5, g, -5));
        run(String.format("fill %d %d %d %d %d %d wheat[age=7]", x - 5, g, -3, x + 5, g, 0));
        run(String.format("fill %d %d %d %d %d %d air", x - 1, g, 0, x + 5, g, 0));
        run(String.format("fill %d %d %d %d %d %d wheat[age=1]", x + 2, g, 0, x + 5, g, 0));
        run(String.format("fill %d %d %d %d %d %d oak_fence", x - 6, g, -9, x + 6, g, -9));
        run(String.format("setblock %d %d %d chest[facing=south]", x - 7, g, 2));
        run(String.format("setblock %d %d %d hay_block", x + 8, g, 2));
        run(String.format("setblock %d %d %d hay_block", x + 8, g, 1));
        run(String.format("setblock %d %d %d composter", x + 7, g, 1));
        tree(x - 9, -12, "oak");
        tree(x + 10, -13, "oak");
        robot("Harvester", "workshop", x - 1, 0, Direction.WEST, g - 0.0625);
        robot("Planter", "mint", x + 1, 0, Direction.WEST, g - 0.0625);
        shootAt("gallery-2-farm", x + 4.0, g + 2.4, 3.5, x + -0.5, g + 0.0, -3.0);
    }

    // A small house going up: one robot on the wall, one handing up planks from the ground.
    private void building(int x) {
        go(x);
        ground(x, 0, 16);
        run(String.format("fill %d %d %d %d %d %d stone_bricks", x - 3, g - 1, -7, x + 3, g - 1, -1));
        run(String.format("fill %d %d %d %d %d %d oak_planks hollow", x - 3, g, -7, x + 3, g + 2, -1));
        run(String.format("fill %d %d %d %d %d %d air", x - 2, g + 3, -6, x + 2, g + 3, -2));
        for (int[] c : new int[][] {{-3, -7}, {3, -7}, {-3, -1}, {3, -1}}) {
            run(String.format("fill %d %d %d %d %d %d oak_log", x + c[0], g, c[1], x + c[0], g + 3, c[1]));
        }
        run(String.format("fill %d %d %d %d %d %d air", x - 2, g + 2, -1, x + 2, g + 2, -1));
        run(String.format("fill %d %d %d %d %d %d air", x + 3, g + 2, -6, x + 3, g + 2, -2));
        run(String.format("fill %d %d %d %d %d %d air", x, g, -1, x, g + 1, -1));
        run(String.format("setblock %d %d %d oak_door[facing=south,half=lower]", x, g, -1));
        run(String.format("setblock %d %d %d oak_door[facing=south,half=upper]", x, g + 1, -1));
        run(String.format("setblock %d %d %d glass_pane", x - 2, g + 1, -1));
        run(String.format("setblock %d %d %d glass_pane", x + 2, g + 1, -1));
        run(String.format("setblock %d %d %d oak_planks", x - 2, g + 2, -1));
        run(String.format("setblock %d %d %d oak_planks", x - 1, g + 2, -1));
        run(String.format("fill %d %d %d %d %d %d oak_planks", x + 3, g + 2, -6, x + 3, g + 2, -5));
        run(String.format("fill %d %d %d %d %d %d oak_planks", x + 5, g, 1, x + 6, g, 1));
        run(String.format("setblock %d %d %d oak_planks", x + 5, g + 1, 1));
        tree(x - 9, -10, "oak");
        tree(x + 10, -12, "birch");
        robot("Builder", "industrial", x, -1, Direction.EAST, g + 2.0);
        robot("Helper", "workshop", x + 4, 0, Direction.WEST);
        shootAt("gallery-3-building", x + 5.5, g + 2.6, 5.0, x + 0.5, g + 1.2, -3.0);
    }

    // Wood: one tree is down to its stump, the robot works on the next.
    private void trees(int x) {
        go(x);
        ground(x, 0, 18);
        tree(x - 5, -6, "oak");
        tree(x + 1, -8, "oak");
        tree(x + 6, -5, "birch");
        tree(x - 10, -12, "oak");
        tree(x + 11, -13, "birch");
        run(String.format("setblock %d %d %d oak_log", x - 1, g, -2));
        run(String.format("setblock %d %d %d chest[facing=south]", x + 3, g, 1));
        flowers(x, 0, 8);
        robot("Lumberjack", "industrial", x - 4, -6, Direction.WEST);
        shootAt("gallery-4-trees", x + -1.0, g + 1.6, -1.5, x + -4.5, g + 1.0, -5.5);
    }

    // A hillside of stone with a tunnel; the robot mines the ore beside it.
    private void mining(int x) {
        go(x);
        ground(x, 0, 18);
        for (int step = 0; step < 6; step++) {
            int z = -2 - step;
            run(String.format("fill %d %d %d %d %d %d stone", x - 10 + step, g, z, x + 10 - step, g + 2 + step, -16));
        }
        run(String.format("fill %d %d %d %d %d %d dirt replace stone", x - 10, g + 2, -16, x + 10, g + 7, -2));
        run(String.format("fill %d %d %d %d %d %d stone replace dirt", x - 10, g + 2, -16, x + 10, g + 5, -6));
        topsoil(x);
        run(String.format("fill %d %d %d %d %d %d air", x, g, -2, x + 1, g + 1, -12));
        run(String.format("setblock %d %d %d coal_ore", x - 1, g + 1, -4));
        run(String.format("setblock %d %d %d iron_ore", x + 2, g, -5));
        run(String.format("setblock %d %d %d copper_ore", x + 2, g + 1, -7));
        run(String.format("setblock %d %d %d coal_ore", x - 1, g, -8));
        run(String.format("setblock %d %d %d diamond_ore", x - 1, g + 1, -10));
        run(String.format("setblock %d %d %d wall_torch[facing=east]", x, g + 1, -6));
        run(String.format("setblock %d %d %d wall_torch[facing=west]", x + 1, g + 1, -9));
        run(String.format("setblock %d %d %d coal_ore", x - 4, g + 1, -2));
        run(String.format("setblock %d %d %d iron_ore", x + 5, g, -2));
        robot("Miner", "workshop", x + 1, -5, Direction.EAST);
        shootAt("gallery-5-mining", x + 1.0, g + 1.1, -0.5, x + 1.5, g + 0.5, -5.5);
    }

    // Building with shapes: a glass dome over a garden, made by one program.
    private void dome(int x) {
        go(x);
        ground(x, 0, 18);
        int cx = x, cz = -6, r = 6;
        server.runOnServer(s -> {
            var level = s.overworld();
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = 0; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (d <= r + 0.5 && d > r - 0.5) {
                            level.setBlock(new BlockPos(cx + dx, g + dy, cz + dz), Blocks.GLASS.defaultBlockState(), 2);
                        }
                    }
                }
            }
        });
        run(String.format("fill %d %d %d %d %d %d air", cx - 1, g, cz + r - 1, cx + 1, g + 2, cz + r + 1));
        run(String.format("fill %d %d %d %d %d %d stone_bricks", cx - 7, g - 1, cz - 7, cx + 7, g - 1, cz + 7));
        run(String.format("fill %d %d %d %d %d %d grass_block", cx - 5, g - 1, cz - 5, cx + 5, g - 1, cz + 5));
        flowersIn(cx, cz, 4);
        tree(cx + 1, cz - 1, "azalea_tree");
        tree(x - 12, -14, "oak");
        tree(x + 13, -12, "birch");
        robot("Gardener", "mint", x + 3, 3, Direction.WEST);
        shootAt("gallery-6-dome", x + 6.5, g + 2.4, 6.0, x + 0.5, g + 1.8, -5.0);
    }

    // A bridge over a river, half built: the robot lays the next plank.
    private void bridge(int x) {
        go(x);
        ground(x, 0, 18);
        run(String.format("fill %d %d %d %d %d %d air", x - 18, g - 3, -3, x + 18, g - 1, 3));
        run(String.format("fill %d %d %d %d %d %d water", x - 18, g - 3, -3, x + 18, g - 2, 3));
        run(String.format("fill %d %d %d %d %d %d sand", x - 18, g - 4, -3, x + 18, g - 4, 3));
        run(String.format("fill %d %d %d %d %d %d oak_planks", x, g - 1, -6, x + 2, g - 1, 1));
        run(String.format("fill %d %d %d %d %d %d oak_fence", x, g, -6, x, g, 1));
        run(String.format("fill %d %d %d %d %d %d oak_fence", x + 2, g, -6, x + 2, g, 1));
        run(String.format("fill %d %d %d %d %d %d oak_planks", x, g - 1, 4, x + 2, g - 1, 6));
        run(String.format("setblock %d %d %d chest[facing=north]", x + 4, g, -6));
        tree(x - 9, -10, "oak");
        tree(x + 11, 9, "oak");
        tree(x + 9, -12, "birch");
        flowers(x, 0, 14);
        robot("Bridge builder", "workshop", x + 1, 1, Direction.SOUTH);
        shootAt("gallery-7-bridge", x + 6.5, g + 2.4, 5.5, x + 1.5, g + 0.0, -0.5);
    }

    // The same robot in six colors (/robot color).
    private void colors(int x) {
        go(x);
        ground(x, 0, 14);
        int[] colors = {0xE53935, 0xFB8C00, 0xFDD835, 0x43A047, 0x1E88E5, 0x8E24AA};
        String[] skins = {"workshop", "industrial", "mint", "workshop", "industrial", "mint"};
        for (int i = 0; i < colors.length; i++) {
            int color = colors[i];
            robot("Color " + i, skins[i], x - 5 + 2 * i, 0, Direction.SOUTH);
            RobotLinks.Key key = new RobotLinks.Key(owner, "Color " + i);
            server.runOnServer(s -> RobotManager.robot(key).setPrimaryColor(color));
        }
        tree(x - 10, -8, "oak");
        tree(x + 11, -9, "oak");
        flowers(x, 0, 8);
        shootAt("gallery-8-colors", x + 0.5, g + 1.0, 5.0, x + 0.5, g + 0.4, 0.5);
    }

    // A sheep pen: the robot puts up the last piece of fence.
    private void pen(int x) {
        go(x);
        ground(x, 0, 18);
        run(String.format("fill %d %d %d %d %d %d oak_fence", x - 5, g, -10, x + 5, g, -2));
        run(String.format("fill %d %d %d %d %d %d air", x - 4, g, -9, x + 4, g, -3));
        run(String.format("fill %d %d %d %d %d %d air", x + 2, g, -2, x + 4, g, -2));
        run(String.format("setblock %d %d %d oak_fence_gate[facing=south]", x - 2, g, -2));
        int[] wool = {0, 0, 15, 0, 12, 0};
        for (int i = 0; i < wool.length; i++) {
            run(String.format("summon sheep %d %d %d {NoAI:1b,Color:%db,Rotation:[%df,0f]}", x - 3 + i, g, -5 - (i % 3) * 2, wool[i], i * 60));
        }
        run(String.format("setblock %d %d %d hay_block", x - 4, g, -9));
        run(String.format("setblock %d %d %d water_cauldron[level=3]", x + 4, g, -9));
        tree(x - 10, -14, "oak");
        tree(x + 10, -13, "oak");
        flowers(x, 0, 14);
        robot("Farmer", "industrial", x + 3, -1, Direction.NORTH);
        shootAt("gallery-9-pen", x + 6.0, g + 3.2, 3.0, x + 0.0, g + 0.0, -5.0);
    }

    // A class: each pupil's robot builds inside its own plot, marked with Border blocks.
    private void classroom(int x) {
        go(x);
        ground(x, 0, 20);
        int[] plots = {-9, 0, 9};
        for (int plot : plots) {
            int px = x + plot;
            run(String.format("fill %d %d %d %d %d %d halisoncode:border outline", px - 3, g - 1, -9, px + 3, g - 1, -3));
            run(String.format("fill %d %d %d %d %d %d grass_block", px - 2, g - 1, -8, px + 2, g - 1, -4));
        }
        run(String.format("fill %d %d %d %d %d %d stone_bricks hollow", x - 10, g, -7, x - 8, g + 4, -5));
        run(String.format("setblock %d %d %d lantern", x - 9, g + 5, -6));
        for (int k = 0; k < 3; k++) {
            run(String.format("fill %d %d %d %d %d %d sandstone", x - 2 + k, g + k, -8 + k, x + 2 - k, g + k, -4 - k));
        }
        run(String.format("fill %d %d %d %d %d %d spruce_planks hollow", x + 7, g, -8, x + 11, g + 2, -5));
        run(String.format("fill %d %d %d %d %d %d spruce_slab", x + 7, g + 3, -8, x + 11, g + 3, -5));
        run(String.format("fill %d %d %d %d %d %d air", x + 9, g, -5, x + 9, g + 1, -5));
        robot("Pupil 1", "workshop", x - 9, -3, Direction.SOUTH);
        robot("Pupil 2", "mint", x, -3, Direction.SOUTH);
        robot("Pupil 3", "industrial", x + 9, -3, Direction.SOUTH);
        tree(x - 16, -14, "oak");
        tree(x + 16, -13, "birch");
        shootAt("gallery-10-classroom", x + 0.5, g + 7.0, 5.5, x + 0.5, g + 0.5, -5.5);
    }

    // Evening: the robot lights a path with torches.
    private void torches(int x) {
        go(x);
        ground(x, 0, 18);
        run("time set 12600");
        run(String.format("fill %d %d %d %d %d %d dirt_path", x, g - 1, -16, x + 1, g - 1, 4));
        for (int z = -14; z <= 0; z += 4) {
            run(String.format("setblock %d %d %d torch", x - 1, g, z));
            run(String.format("setblock %d %d %d torch", x + 2, g, z));
        }
        tree(x - 6, -10, "oak");
        tree(x + 7, -6, "oak");
        tree(x - 5, -1, "birch");
        flowers(x, 0, 12);
        robot("Lamplighter", "mint", x + 1, 3, Direction.EAST);
        shootAt("gallery-11-torches", x + 1.0, g + 1.5, 7.5, x + 1.0, g + 0.8, 0.0);
    }

    private void flowersIn(int cx, int cz, int r) {
        String[] kinds = {"dandelion", "poppy", "cornflower", "allium", "oxeye_daisy", "azure_bluet"};
        java.util.Random random = new java.util.Random(cx);
        for (int i = 0; i < 16; i++) {
            int dx = random.nextInt(2 * r + 1) - r, dz = random.nextInt(2 * r + 1) - r;
            run(String.format("setblock %d %d %d %s keep", cx + dx, g, cz + dz, kinds[random.nextInt(kinds.length)]));
        }
    }

    private void topsoil(int x) {
        for (int dx = -10; dx <= 10; dx++) {
            for (int z = -16; z <= -2; z++) {
                int ddx = dx, zz = z;
                int h = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, x + ddx, zz));
                if (h > g) run(String.format("setblock %d %d %d grass_block", x + dx, h - 1, z));
            }
        }
    }

    // Loads the scene's chunks before anything is built there: commands fail on unloaded chunks.
    private void go(int x) {
        run(String.format("tp @a %d %d %d", x, g + 30, 20));
        context.waitTicks(60);
        try {
            world.getConnection().waitForChunksRender();
        } catch (AssertionError e) {
            context.waitTicks(100);
        }
    }

    private void ground(int x, int z, int r) {
        run(String.format("fill %d %d %d %d %d %d air", x - r, g, z - r, x + r, g + 12, z + r));
    }

    private void flowers(int x, int z, int r) {
        String[] kinds = {"dandelion", "poppy", "short_grass", "short_grass", "cornflower", "short_grass", "oxeye_daisy"};
        java.util.Random random = new java.util.Random(x * 31L + z);
        for (int i = 0; i < r * 4; i++) {
            int dx = random.nextInt(2 * r + 1) - r, dz = random.nextInt(2 * r + 1) - r;
            if (Math.abs(dx) < 4 && Math.abs(dz) < 3) continue;
            run(String.format("setblock %d %d %d %s keep", x + dx, g, z + dz, kinds[random.nextInt(kinds.length)]));
        }
    }

    private void tree(int x, int z, String kind) {
        run(String.format("place feature minecraft:%s %d %d %d", kind, x, g, z));
    }

    private void robot(String name, String skin, int x, int z, Direction facing) {
        robot(name, skin, x, z, facing, g);
    }

    private void robot(String name, String skin, int x, int z, Direction facing, double y) {
        RobotLinks.Key key = new RobotLinks.Key(owner, name);
        server.runOnServer(s -> {
            var robot = RobotManager.spawn(s.overworld(), key, new Vec3(x + 0.5, y, z + 0.5), facing);
            robot.setSkin(skin);
            robot.setCustomNameVisible(false);
        });
    }

    private void shootAt(String name, double x, double eyeY, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - eyeY, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        shoot(name, x, eyeY, z, yaw, pitch);
    }

    private void shoot(String name, double x, double eyeY, double z, float yaw, float pitch) {
        run(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", x, eyeY - 1.62, z, yaw, pitch));
        context.waitTicks(20);
        try {
            world.getConnection().waitForChunksRender();
        } catch (AssertionError e) {
            context.waitTicks(100);
        }
        context.waitTicks(40);
        context.takeScreenshot(TestScreenshotOptions.of(name).withSize(W, H).disableCounterPrefix().withDestinationDir(out));
    }

    private void run(String command) {
        server.runCommand(command);
    }
}
