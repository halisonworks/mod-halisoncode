package halisoncode.robot;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

// Issue #512: the boxes of the world calls and the letters blocks.print writes.
class WorldShapesTest {
    @Test
    void fontLettersAreSevenHighWithAGapBetween() {
        assertEquals(3, BlockFont.width("I"));
        assertEquals(3 + 1 + 5, BlockFont.width("IA"));
        assertEquals(BlockFont.width("hei"), BlockFont.width("HEI"));
        assertEquals(BlockFont.width("æøå"), 5 + 1 + 5 + 1 + 5);
        assertEquals(BlockFont.width("?"), BlockFont.width("§"));
        List<int[]> i = BlockFont.cells("I");
        assertEquals(11, i.size());
        for (int[] cell : i) assertTrue(cell[1] >= 0 && cell[1] < BlockFont.HEIGHT && cell[0] >= 0 && cell[0] < 3);
        assertTrue(BlockFont.cells(" ").isEmpty());
    }

    @Test
    void printRunsAlongItsCompassDirection() {
        RobotCommand east = new RobotCommand(RobotCommand.Op.PRINT, 10, 64, 10, 1, 0, 0, 41, 0, "II");
        assertArrayEquals(new int[]{10, 64, 10, 16, 70, 10}, WorldShapes.box(east));
        RobotCommand north = new RobotCommand(RobotCommand.Op.PRINT, 10, 64, 10, 0, 0, 0, 41, 0, "II");
        assertArrayEquals(new int[]{10, 64, 4, 10, 70, 10}, WorldShapes.box(north));
        for (int[] p : WorldShapes.print(north)) {
            assertEquals(10, p[0]);
            assertTrue(p[2] <= 10 && p[2] >= 4);
        }
        assertEquals(22, WorldShapes.print(east).size());
    }

    @Test
    void cloneDestinationHasTheSourcesSize() {
        RobotCommand c = new RobotCommand(RobotCommand.Op.CLONE, 4, 0, 4, 0, 2, 0, RobotCommand.ANY_BLOCK, 0, null, List.of(10, 5, 10, 0));
        assertArrayEquals(new int[]{0, 0, 0, 4, 2, 4}, WorldShapes.box(c));
        assertArrayEquals(new int[]{10, 5, 10, 14, 7, 14}, WorldShapes.destination(c));
        assertFalse(WorldShapes.overlap(WorldShapes.box(c), WorldShapes.destination(c)));
        assertTrue(WorldShapes.overlap(new int[]{0, 0, 0, 4, 4, 4}, new int[]{4, 4, 4, 8, 8, 8}));
    }
}
