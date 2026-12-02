package halisoncode.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class BlockIdsTest {
    @Test
    void roundTripsCommonBlocks() {
        assertEquals(0, BlockIds.fromModern("minecraft:air"));
        assertEquals(1, BlockIds.fromModern("minecraft:stone"));
        assertEquals(1 | 1 << 16, BlockIds.fromModern("minecraft:granite"));
        assertEquals(24 | 1 << 16, BlockIds.fromModern("minecraft:chiseled_sandstone"));
        assertEquals(35 | 14 << 16, BlockIds.byName("red_wool"));
        assertEquals(162 | 1 << 16, BlockIds.byName("DARK_OAK_LOG"));
        for (String name : new String[] {"STONE", "GRANITE", "SPRUCE_PLANKS", "BLACK_WOOL", "ACACIA_LEAVES", "OBSIDIAN"}) {
            int code = BlockIds.byName(name);
            assertEquals(name, BlockIds.name(code));
            assertEquals(code, BlockIds.fromModern(BlockIds.toModern(code)));
        }
        assertEquals(1, BlockIds.data(BlockIds.byName("GRANITE")));
    }

    // Issue #512: blockByName takes a Java id with or without its namespace, or a name from the editor's block list.
    @Test
    void looksBlocksUpByName() {
        int planks = BlockIds.byName("OAK_PLANKS");
        for (String name : new String[] {"oak_planks", "minecraft:oak_planks", "Minecraft:Oak_Planks", "OakPlanks", "oak planks", " OAK_PLANKS "}) {
            assertEquals(planks, BlockIds.lookup(name), name);
        }
        assertEquals(BlockIds.byName("GRASS"), BlockIds.lookup("grass_block"));
        assertEquals(BlockIds.byName("GRASS"), BlockIds.lookup("Grass"));
        assertEquals(0, BlockIds.lookup("air"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.lookup("sculk"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.lookup(""));
        assertEquals("no Java block for id 5 with data 9", BlockIds.unknown(5 | 9 << 16));
    }

    @Test
    void unknownBlocksFallBack() {
        assertEquals(BlockIds.UNKNOWN, BlockIds.fromModern("minecraft:sculk"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.byName("nope"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.data(BlockIds.UNKNOWN));
        assertNull(BlockIds.toModern(999));
    }
}
