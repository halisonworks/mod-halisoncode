package halisoncode.robot;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the world calls of issue #512 act: the box each one changes, clone's destination and the blocks of a printed
 * text. Plain Java so it is unit-testable without Minecraft; WorldBuilds does the edits.
 */
public final class WorldShapes {
    // CompassDirection: North, East, South, West as x and z steps.
    private static final int[] STEP_X = {0, 1, 0, -1}, STEP_Z = {-1, 0, 1, 0};

    private WorldShapes() {
    }

    /** The box a world call reads or changes, lowest corner first: replace's box, clone's source, print's letters. */
    public static int[] box(RobotCommand c) {
        return switch (c.op()) {
            case REPLACE, CLONE -> new int[]{Math.min(c.a(), c.d()), Math.min(c.b(), c.e()), Math.min(c.c(), c.f()),
                    Math.max(c.a(), c.d()), Math.max(c.b(), c.e()), Math.max(c.c(), c.f())};
            case PRINT -> {
                int last = BlockFont.width(c.text()) - 1;
                int x = c.a() + STEP_X[c.d()] * last, z = c.c() + STEP_Z[c.d()] * last;
                yield new int[]{Math.min(c.a(), x), c.b(), Math.min(c.c(), z), Math.max(c.a(), x), c.b() + BlockFont.HEIGHT - 1, Math.max(c.c(), z)};
            }
            default -> throw new IllegalArgumentException("not a world call: " + c.op());
        };
    }

    /** Clone's destination box: the source's size with its lowest corner at the destination. */
    public static int[] destination(RobotCommand c) {
        int[] b = box(c);
        int x = c.more().get(0), y = c.more().get(1), z = c.more().get(2);
        return new int[]{x, y, z, x + b[3] - b[0], y + b[4] - b[1], z + b[5] - b[2]};
    }

    public static boolean overlap(int[] p, int[] q) {
        return p[0] <= q[3] && q[0] <= p[3] && p[1] <= q[4] && q[1] <= p[4] && p[2] <= q[5] && q[2] <= p[5];
    }

    /** Every block of a printed text as world {@code {x, y, z}}, letter by letter from the start. */
    public static List<int[]> print(RobotCommand c) {
        List<int[]> blocks = new ArrayList<>();
        for (int[] cell : BlockFont.cells(c.text())) {
            blocks.add(new int[]{c.a() + STEP_X[c.d()] * cell[0], c.b() + cell[1], c.c() + STEP_Z[c.d()] * cell[0]});
        }
        return blocks;
    }
}
