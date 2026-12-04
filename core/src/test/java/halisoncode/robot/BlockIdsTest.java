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
        assertEquals(BlockIds.UNKNOWN, BlockIds.lookup("wall_torch"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.lookup(""));
        assertEquals("no Java block for id 5 with data 9", BlockIds.unknown(5 | 9 << 16));
    }

    // Issue #512: a lever, repeater or comparator code keeps its block whatever its state; other data values do not.
    @Test
    void stateVariantsAreTheirBlock() {
        int repeater = BlockIds.REPEATER | (1 | 1 << 2) << 16;
        assertEquals("minecraft:repeater", BlockIds.toModern(repeater));
        assertEquals("minecraft:repeater", ItemIds.toModern(repeater));
        assertEquals(BlockIds.REPEATER, BlockIds.withoutState(repeater));
        assertEquals(true, BlockIds.hasState(repeater));
        assertEquals(true, BlockIds.hasState(BlockIds.LEVER | 7 << 16));
        assertEquals(false, BlockIds.hasState(BlockIds.LEVER | 8 << 16));
        assertNull(BlockIds.toModern(BlockIds.COMPARATOR | 8 << 16));
        assertEquals(false, BlockIds.hasState(BlockIds.byName("GRANITE")));
        assertEquals(BlockIds.byName("GRANITE"), BlockIds.withoutState(BlockIds.byName("GRANITE")));
        assertEquals(BlockIds.REPEATER, BlockIds.fromModern("minecraft:repeater"));
    }

    // Issue #29: a modern block's code is its item's code, so values programs already hold stay the same.
    @Test
    void modernBlocksHaveTheirItemCode() {
        for (String id : new String[] {"cherry_planks", "deepslate", "copper_block", "mangrove_log", "sculk", "iron_chain"}) {
            int code = BlockIds.fromModern("minecraft:" + id);
            assertEquals(ItemIds.byName(id), code, id);
            assertEquals("minecraft:" + id, BlockIds.toModern(code), id);
            assertEquals(code, BlockIds.lookup(id), id);
            assertEquals(0, BlockIds.data(code), id);
            assertEquals(false, BlockIds.hasState(code), id);
            assertEquals(code, BlockIds.withoutState(code), id);
        }
        assertEquals(BlockIds.byName("CHERRY_PLANKS"), BlockIds.lookup("CherryPlanks"));
        // The legacy SMOOTH_SANDSTONE is cut sandstone; Java's own smooth sandstone has a name of its own.
        assertEquals("minecraft:cut_sandstone", BlockIds.toModern(BlockIds.byName("SMOOTH_SANDSTONE")));
        assertEquals("minecraft:smooth_sandstone", BlockIds.toModern(BlockIds.byName("SMOOTH_SANDSTONE_BLOCK")));
        // Items that are not blocks stay out.
        assertEquals(BlockIds.UNKNOWN, BlockIds.fromModern("minecraft:iron_ingot"));
        assertEquals(1131, BlockIds.modernIds().size());
    }

    @Test
    void unknownBlocksFallBack() {
        assertEquals(BlockIds.UNKNOWN, BlockIds.fromModern("minecraft:nether_portal"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.byName("nope"));
        assertEquals(BlockIds.UNKNOWN, BlockIds.data(BlockIds.UNKNOWN));
        assertNull(BlockIds.toModern(999));
    }
}
