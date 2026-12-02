package halisoncode.robot;

import java.util.HashMap;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

/**
 * Encoded block ids as programs see them: {@code id | data << 16}, where {@code id} is the legacy (pre-flattening)
 * numeric block id and {@code data} its data value. The numbers are public game facts (Minecraft Wiki data values,
 * PrismarineJS minecraft-data); the constant names are ours. Plain Java so it is unit-testable without Minecraft;
 * the server resolves the modern id through the block registry.
 */
public final class BlockIds {
    /** What {@code inspect} returns for a block that has no entry. Never a valid code: 0 is air. */
    public static final int UNKNOWN = -1;

    private static final Map<String, Integer> BY_NAME = new HashMap<>();
    private static final Map<Integer, String> NAME_BY_CODE = new HashMap<>();
    private static final Map<Integer, String> MODERN_BY_CODE = new HashMap<>();
    private static final Map<String, Integer> CODE_BY_MODERN = new HashMap<>();
    /** The legacy ids whose data value is a state, with the highest data value that has a meaning. */
    private static final Map<Integer, Integer> STATE_DATA = new HashMap<>();
    /** The legacy ids of the blocks blocks.lever, repeater and comparator make (issue #512). */
    public static final int LEVER = 69, REPEATER = 93, COMPARATOR = 149;

    // shortcut: common blocks only, no items and no modern-only blocks; extend (own ids from 256 up for modern blocks) in step 3.
    static {
        add("AIR", 0, 0, "air");
        add("STONE", 1, 0, "stone");
        add("GRANITE", 1, 1, "granite");
        add("POLISHED_GRANITE", 1, 2, "polished_granite");
        add("DIORITE", 1, 3, "diorite");
        add("POLISHED_DIORITE", 1, 4, "polished_diorite");
        add("ANDESITE", 1, 5, "andesite");
        add("POLISHED_ANDESITE", 1, 6, "polished_andesite");
        add("GRASS", 2, 0, "grass_block");
        add("DIRT", 3, 0, "dirt");
        add("COARSE_DIRT", 3, 1, "coarse_dirt");
        add("PODZOL", 3, 2, "podzol");
        add("COBBLESTONE", 4, 0, "cobblestone");
        String[] woods = {"OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK"};
        for (int i = 0; i < woods.length; i++) add(woods[i] + "_PLANKS", 5, i, woods[i].toLowerCase(Locale.ROOT) + "_planks");
        add("BEDROCK", 7, 0, "bedrock");
        add("WATER", 9, 0, "water");
        add("LAVA", 11, 0, "lava");
        add("SAND", 12, 0, "sand");
        add("RED_SAND", 12, 1, "red_sand");
        add("GRAVEL", 13, 0, "gravel");
        add("GOLD_ORE", 14, 0, "gold_ore");
        add("IRON_ORE", 15, 0, "iron_ore");
        add("COAL_ORE", 16, 0, "coal_ore");
        // Logs and leaves: ids 17/18 hold the first four woods, 162/161 the last two.
        for (int i = 0; i < woods.length; i++) {
            String wood = woods[i].toLowerCase(Locale.ROOT);
            add(woods[i] + "_LOG", i < 4 ? 17 : 162, i % 4, wood + "_log");
            add(woods[i] + "_LEAVES", i < 4 ? 18 : 161, i % 4, wood + "_leaves");
        }
        add("GLASS", 20, 0, "glass");
        add("LAPIS_ORE", 21, 0, "lapis_ore");
        add("LAPIS_BLOCK", 22, 0, "lapis_block");
        add("SANDSTONE", 24, 0, "sandstone");
        add("CHISELED_SANDSTONE", 24, 1, "chiseled_sandstone");
        add("SMOOTH_SANDSTONE", 24, 2, "cut_sandstone");
        String[] colors = {"WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
                "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"};
        for (int i = 0; i < colors.length; i++) add(colors[i] + "_WOOL", 35, i, colors[i].toLowerCase(Locale.ROOT) + "_wool");
        add("GOLD_BLOCK", 41, 0, "gold_block");
        add("IRON_BLOCK", 42, 0, "iron_block");
        add("BRICKS", 45, 0, "bricks");
        add("TNT", 46, 0, "tnt");
        add("BOOKSHELF", 47, 0, "bookshelf");
        add("MOSSY_COBBLESTONE", 48, 0, "mossy_cobblestone");
        add("OBSIDIAN", 49, 0, "obsidian");
        add("TORCH", 50, 0, "torch");
        add("CHEST", 54, 0, "chest");
        add("DIAMOND_ORE", 56, 0, "diamond_ore");
        add("DIAMOND_BLOCK", 57, 0, "diamond_block");
        add("CRAFTING_TABLE", 58, 0, "crafting_table");
        add("FURNACE", 61, 0, "furnace");
        add("REDSTONE_ORE", 73, 0, "redstone_ore");
        add("ICE", 79, 0, "ice");
        add("SNOW_BLOCK", 80, 0, "snow_block");
        add("CLAY", 82, 0, "clay");
        add("NETHERRACK", 87, 0, "netherrack");
        add("SOUL_SAND", 88, 0, "soul_sand");
        add("GLOWSTONE", 89, 0, "glowstone");
        add("STONE_BRICKS", 98, 0, "stone_bricks");
        add("MOSSY_STONE_BRICKS", 98, 1, "mossy_stone_bricks");
        add("CRACKED_STONE_BRICKS", 98, 2, "cracked_stone_bricks");
        add("CHISELED_STONE_BRICKS", 98, 3, "chiseled_stone_bricks");
        add("MELON", 103, 0, "melon");
        add("END_STONE", 121, 0, "end_stone");
        add("EMERALD_ORE", 129, 0, "emerald_ore");
        add("EMERALD_BLOCK", 133, 0, "emerald_block");
        add("REDSTONE_BLOCK", 152, 0, "redstone_block");
        add("QUARTZ_BLOCK", 155, 0, "quartz_block");
        add("TERRACOTTA", 172, 0, "terracotta");
        add("COAL_BLOCK", 173, 0, "coal_block");
        // Issue #512: blocks whose data value is a block state (blocks.repeater, comparator, lever). Data 0 is the
        // block's entry; every data value up to the maximum is the same block in another state (see BlockStates).
        add("LEVER", 69, 0, "lever");
        add("REPEATER", 93, 0, "repeater");
        add("COMPARATOR", 149, 0, "comparator");
        STATE_DATA.put(LEVER, 7);
        STATE_DATA.put(REPEATER, 15);
        STATE_DATA.put(COMPARATOR, 7);
    }

    private BlockIds() {
    }

    private static void add(String name, int id, int data, String modern) {
        int code = encode(id, data);
        BY_NAME.put(name, code);
        NAME_BY_CODE.put(code, name);
        MODERN_BY_CODE.put(code, "minecraft:" + modern);
        CODE_BY_MODERN.put("minecraft:" + modern, code);
    }

    public static int encode(int id, int data) {
        return id | data << 16;
    }

    public static int data(int code) {
        return code == UNKNOWN ? UNKNOWN : code >>> 16;
    }

    /** Code for a modern block id such as {@code minecraft:stone}, or {@link #UNKNOWN}. */
    public static int fromModern(String modernId) {
        return CODE_BY_MODERN.getOrDefault(modernId, UNKNOWN);
    }

    /** Modern block id for a code, or null if the code has no entry. A state variant has its block's id. */
    public static String toModern(int code) {
        return MODERN_BY_CODE.get(withoutState(code));
    }

    /**
     * The block's own code for a state variant such as a repeater facing east with delay 3 (issue #512), else the code
     * as it is. The state itself is in the data value; see BlockStates on the server.
     */
    public static int withoutState(int code) {
        if (code < 0) return code;
        Integer max = STATE_DATA.get(code & 0xFFFF);
        return max != null && code >>> 16 <= max ? code & 0xFFFF : code;
    }

    /** Whether the code's data value is a block state (a lever, repeater or comparator). */
    public static boolean hasState(int code) {
        return code >= 0 && STATE_DATA.containsKey(code & 0xFFFF) && code >>> 16 <= STATE_DATA.get(code & 0xFFFF);
    }

    /** Code for one of our constant names (any case), or {@link #UNKNOWN}. */
    public static int byName(String name) {
        return BY_NAME.getOrDefault(name.toUpperCase(Locale.ROOT), UNKNOWN);
    }

    /**
     * blocks.blockByName (issue #512): a code for one of our constant names ({@code oak_planks}, {@code OakPlanks},
     * {@code oak planks}) or a Java block id ({@code minecraft:oak_planks}, {@code oak_planks}), or {@link #UNKNOWN}.
     */
    public static int lookup(String name) {
        String n = name.trim(), lower = n.toLowerCase(Locale.ROOT);
        int code = fromModern(lower.contains(":") ? lower : "minecraft:" + lower);
        if (code != UNKNOWN) return code;
        code = byName(n.replace(' ', '_').replace('-', '_'));
        if (code != UNKNOWN) return code;
        // CamelCase, as the editor's Block names: OakPlanks is OAK_PLANKS.
        return byName(n.replaceAll("([a-z0-9])([A-Z])", "$1_$2"));
    }

    /**
     * Why a code is refused (issue #512): a Bedrock id and data value that this table does not map to a Java block.
     * blockById and blockWithData make any number; the calls that use it say which one has no match.
     */
    public static String unknown(int code) {
        return "no Java block for id " + (code & 0xFFFF) + " with data " + (code >>> 16);
    }

    public static String name(int code) {
        return NAME_BY_CODE.get(code);
    }

    /** Every modern id in the table, for the GameTest that checks they all exist in the registry. */
    public static Collection<String> modernIds() {
        return Collections.unmodifiableCollection(MODERN_BY_CODE.values());
    }
}
