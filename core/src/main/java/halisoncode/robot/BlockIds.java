package halisoncode.robot;

import java.util.HashMap;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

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

    // Issue #29: every other block of Minecraft 26.3 that has an item with the same id, in block registry order. Such a
    // block has no legacy number; its code is its item's code (ItemIds.ITEM_BASE plus the item's index), so
    // Block.CherryPlanks == Item.CherryPlanks and the item codes programs already hold stay the same. A block with no item
    // of its own (a wall torch, a potted flower, fire) has no entry; see BlockStates.code on the server. Append new blocks
    // at the end.
    private static final String MODERN = """
            cherry_planks pale_oak_wood pale_oak_planks mangrove_planks poplar_planks bamboo_planks bamboo_mosaic oak_sapling
            spruce_sapling birch_sapling jungle_sapling acacia_sapling cherry_sapling dark_oak_sapling pale_oak_sapling
            mangrove_propagule poplar_sapling suspicious_sand suspicious_gravel deepslate_gold_ore deepslate_iron_ore
            deepslate_coal_ore nether_gold_ore cherry_log pale_oak_log mangrove_log poplar_log mangrove_roots
            muddy_mangrove_roots bamboo_block stripped_spruce_log stripped_birch_log stripped_jungle_log stripped_acacia_log
            stripped_cherry_log stripped_dark_oak_log stripped_pale_oak_log stripped_oak_log stripped_mangrove_log
            stripped_poplar_log stripped_bamboo_block oak_wood spruce_wood birch_wood jungle_wood acacia_wood cherry_wood
            dark_oak_wood mangrove_wood poplar_wood stripped_oak_wood stripped_spruce_wood stripped_birch_wood
            stripped_jungle_wood stripped_acacia_wood stripped_cherry_wood stripped_dark_oak_wood stripped_pale_oak_wood
            stripped_mangrove_wood stripped_poplar_wood cherry_leaves pale_oak_leaves mangrove_leaves red_poplar_leaves
            orange_poplar_leaves yellow_poplar_leaves azalea_leaves flowering_azalea_leaves sponge wet_sponge
            deepslate_lapis_ore dispenser note_block white_bed orange_bed magenta_bed light_blue_bed yellow_bed lime_bed
            pink_bed gray_bed light_gray_bed cyan_bed purple_bed blue_bed brown_bed green_bed red_bed black_bed straw_bed
            powered_rail detector_rail sticky_piston cobweb short_grass fern dead_bush bush red_shrub short_dry_grass
            tall_dry_grass seagrass piston white_wool_stairs orange_wool_stairs magenta_wool_stairs light_blue_wool_stairs
            yellow_wool_stairs lime_wool_stairs pink_wool_stairs gray_wool_stairs light_gray_wool_stairs cyan_wool_stairs
            purple_wool_stairs blue_wool_stairs brown_wool_stairs green_wool_stairs red_wool_stairs black_wool_stairs
            white_wool_slab orange_wool_slab magenta_wool_slab light_blue_wool_slab yellow_wool_slab lime_wool_slab
            pink_wool_slab gray_wool_slab light_gray_wool_slab cyan_wool_slab purple_wool_slab blue_wool_slab brown_wool_slab
            green_wool_slab red_wool_slab black_wool_slab dandelion golden_dandelion torchflower poppy blue_orchid allium
            azure_bluet red_tulip orange_tulip white_tulip pink_tulip oxeye_daisy cornflower wither_rose lily_of_the_valley
            brown_mushroom red_mushroom chiseled_bookshelf acacia_shelf bamboo_shelf birch_shelf cherry_shelf crimson_shelf
            dark_oak_shelf jungle_shelf mangrove_shelf oak_shelf pale_oak_shelf poplar_shelf spruce_shelf warped_shelf spawner
            creaking_heart oak_stairs deepslate_diamond_ore wheat farmland oak_sign spruce_sign birch_sign acacia_sign
            cherry_sign jungle_sign dark_oak_sign pale_oak_sign mangrove_sign poplar_sign bamboo_sign oak_door ladder rail
            cobblestone_stairs oak_hanging_sign spruce_hanging_sign birch_hanging_sign acacia_hanging_sign cherry_hanging_sign
            jungle_hanging_sign dark_oak_hanging_sign pale_oak_hanging_sign crimson_hanging_sign warped_hanging_sign
            mangrove_hanging_sign poplar_hanging_sign bamboo_hanging_sign stone_pressure_plate iron_door oak_pressure_plate
            spruce_pressure_plate birch_pressure_plate jungle_pressure_plate acacia_pressure_plate cherry_pressure_plate
            dark_oak_pressure_plate pale_oak_pressure_plate mangrove_pressure_plate poplar_pressure_plate bamboo_pressure_plate
            deepslate_redstone_ore redstone_torch stone_button snow cactus cactus_flower sugar_cane jukebox oak_fence soul_soil
            basalt polished_basalt soul_torch copper_torch carved_pumpkin jack_o_lantern cake white_stained_glass
            orange_stained_glass magenta_stained_glass light_blue_stained_glass yellow_stained_glass lime_stained_glass
            pink_stained_glass gray_stained_glass light_gray_stained_glass cyan_stained_glass purple_stained_glass
            blue_stained_glass brown_stained_glass green_stained_glass red_stained_glass black_stained_glass oak_trapdoor
            spruce_trapdoor birch_trapdoor jungle_trapdoor acacia_trapdoor cherry_trapdoor dark_oak_trapdoor pale_oak_trapdoor
            mangrove_trapdoor poplar_trapdoor bamboo_trapdoor packed_mud mud_bricks infested_stone infested_cobblestone
            infested_stone_bricks infested_mossy_stone_bricks infested_cracked_stone_bricks infested_chiseled_stone_bricks
            brown_mushroom_block red_mushroom_block mushroom_stem iron_bars copper_bars exposed_copper_bars
            weathered_copper_bars oxidized_copper_bars waxed_copper_bars waxed_exposed_copper_bars waxed_weathered_copper_bars
            waxed_oxidized_copper_bars iron_chain copper_chain exposed_copper_chain weathered_copper_chain oxidized_copper_chain
            waxed_copper_chain waxed_exposed_copper_chain waxed_weathered_copper_chain waxed_oxidized_copper_chain glass_pane
            pumpkin vine glow_lichen resin_clump oak_fence_gate brick_stairs stone_brick_stairs mud_brick_stairs mycelium
            lily_pad resin_block resin_bricks resin_brick_stairs resin_brick_slab resin_brick_wall chiseled_resin_bricks
            nether_bricks nether_brick_fence nether_brick_stairs nether_wart enchanting_table brewing_stand cauldron
            end_portal_frame dragon_egg redstone_lamp shelf_mushroom sandstone_stairs deepslate_emerald_ore ender_chest
            tripwire_hook spruce_stairs birch_stairs jungle_stairs command_block beacon cobblestone_wall mossy_cobblestone_wall
            flower_pot oak_button spruce_button birch_button jungle_button acacia_button cherry_button dark_oak_button
            pale_oak_button mangrove_button poplar_button bamboo_button skeleton_skull wither_skeleton_skull zombie_head
            player_head creeper_head dragon_head piglin_head anvil chipped_anvil damaged_anvil trapped_chest
            light_weighted_pressure_plate heavy_weighted_pressure_plate daylight_detector nether_quartz_ore hopper
            chiseled_quartz_block quartz_pillar quartz_stairs activator_rail dropper white_terracotta orange_terracotta
            magenta_terracotta light_blue_terracotta yellow_terracotta lime_terracotta pink_terracotta gray_terracotta
            light_gray_terracotta cyan_terracotta purple_terracotta blue_terracotta brown_terracotta green_terracotta
            red_terracotta black_terracotta white_stained_glass_pane orange_stained_glass_pane magenta_stained_glass_pane
            light_blue_stained_glass_pane yellow_stained_glass_pane lime_stained_glass_pane pink_stained_glass_pane
            gray_stained_glass_pane light_gray_stained_glass_pane cyan_stained_glass_pane purple_stained_glass_pane
            blue_stained_glass_pane brown_stained_glass_pane green_stained_glass_pane red_stained_glass_pane
            black_stained_glass_pane acacia_stairs cherry_stairs dark_oak_stairs pale_oak_stairs mangrove_stairs poplar_stairs
            bamboo_stairs bamboo_mosaic_stairs slime_block barrier light iron_trapdoor prismarine prismarine_bricks
            dark_prismarine prismarine_stairs prismarine_brick_stairs dark_prismarine_stairs prismarine_slab
            prismarine_brick_slab dark_prismarine_slab sea_lantern hay_block white_carpet orange_carpet magenta_carpet
            light_blue_carpet yellow_carpet lime_carpet pink_carpet gray_carpet light_gray_carpet cyan_carpet purple_carpet
            blue_carpet brown_carpet green_carpet red_carpet black_carpet packed_ice sunflower lilac rose_bush peony tall_grass
            large_fern white_banner orange_banner magenta_banner light_blue_banner yellow_banner lime_banner pink_banner
            gray_banner light_gray_banner cyan_banner purple_banner blue_banner brown_banner green_banner red_banner
            black_banner red_sandstone chiseled_red_sandstone cut_red_sandstone red_sandstone_stairs oak_slab spruce_slab
            birch_slab jungle_slab acacia_slab cherry_slab dark_oak_slab pale_oak_slab mangrove_slab poplar_slab bamboo_slab
            bamboo_mosaic_slab stone_slab sandstone_slab cut_sandstone_slab petrified_oak_slab cobblestone_slab brick_slab
            stone_brick_slab mud_brick_slab nether_brick_slab quartz_slab red_sandstone_slab cut_red_sandstone_slab smooth_stone
            smooth_stone_slab smooth_sandstone smooth_quartz smooth_red_sandstone spruce_fence_gate birch_fence_gate
            jungle_fence_gate acacia_fence_gate cherry_fence_gate dark_oak_fence_gate pale_oak_fence_gate mangrove_fence_gate
            poplar_fence_gate bamboo_fence_gate spruce_fence birch_fence jungle_fence acacia_fence cherry_fence dark_oak_fence
            pale_oak_fence mangrove_fence poplar_fence bamboo_fence spruce_door birch_door jungle_door acacia_door cherry_door
            dark_oak_door pale_oak_door mangrove_door poplar_door bamboo_door end_rod chorus_plant chorus_flower purpur_block
            purpur_slab purpur_pillar purpur_stairs end_stone_bricks pitcher_plant dirt_path repeating_command_block
            chain_command_block magma_block nether_wart_block red_nether_bricks bone_block structure_void observer shulker_box
            white_shulker_box orange_shulker_box magenta_shulker_box light_blue_shulker_box yellow_shulker_box lime_shulker_box
            pink_shulker_box gray_shulker_box light_gray_shulker_box cyan_shulker_box purple_shulker_box blue_shulker_box
            brown_shulker_box green_shulker_box red_shulker_box black_shulker_box white_glazed_terracotta
            orange_glazed_terracotta magenta_glazed_terracotta light_blue_glazed_terracotta yellow_glazed_terracotta
            lime_glazed_terracotta pink_glazed_terracotta gray_glazed_terracotta light_gray_glazed_terracotta
            cyan_glazed_terracotta purple_glazed_terracotta blue_glazed_terracotta brown_glazed_terracotta
            green_glazed_terracotta red_glazed_terracotta black_glazed_terracotta white_concrete orange_concrete
            magenta_concrete light_blue_concrete yellow_concrete lime_concrete pink_concrete gray_concrete light_gray_concrete
            cyan_concrete purple_concrete blue_concrete brown_concrete green_concrete red_concrete black_concrete
            white_concrete_stairs orange_concrete_stairs magenta_concrete_stairs light_blue_concrete_stairs
            yellow_concrete_stairs lime_concrete_stairs pink_concrete_stairs gray_concrete_stairs light_gray_concrete_stairs
            cyan_concrete_stairs purple_concrete_stairs blue_concrete_stairs brown_concrete_stairs green_concrete_stairs
            red_concrete_stairs black_concrete_stairs white_concrete_slab orange_concrete_slab magenta_concrete_slab
            light_blue_concrete_slab yellow_concrete_slab lime_concrete_slab pink_concrete_slab gray_concrete_slab
            light_gray_concrete_slab cyan_concrete_slab purple_concrete_slab blue_concrete_slab brown_concrete_slab
            green_concrete_slab red_concrete_slab black_concrete_slab white_concrete_powder orange_concrete_powder
            magenta_concrete_powder light_blue_concrete_powder yellow_concrete_powder lime_concrete_powder pink_concrete_powder
            gray_concrete_powder light_gray_concrete_powder cyan_concrete_powder purple_concrete_powder blue_concrete_powder
            brown_concrete_powder green_concrete_powder red_concrete_powder black_concrete_powder kelp dried_kelp_block
            turtle_egg sniffer_egg dried_ghast dead_tube_coral_block dead_brain_coral_block dead_bubble_coral_block
            dead_fire_coral_block dead_horn_coral_block tube_coral_block brain_coral_block bubble_coral_block fire_coral_block
            horn_coral_block dead_tube_coral dead_brain_coral dead_bubble_coral dead_fire_coral dead_horn_coral tube_coral
            brain_coral bubble_coral fire_coral horn_coral dead_tube_coral_fan dead_brain_coral_fan dead_bubble_coral_fan
            dead_fire_coral_fan dead_horn_coral_fan tube_coral_fan brain_coral_fan bubble_coral_fan fire_coral_fan
            horn_coral_fan sea_pickle blue_ice conduit bamboo polished_granite_stairs smooth_red_sandstone_stairs
            mossy_stone_brick_stairs polished_diorite_stairs mossy_cobblestone_stairs end_stone_brick_stairs stone_stairs
            smooth_sandstone_stairs smooth_quartz_stairs granite_stairs andesite_stairs red_nether_brick_stairs
            polished_andesite_stairs diorite_stairs polished_granite_slab smooth_red_sandstone_slab mossy_stone_brick_slab
            polished_diorite_slab mossy_cobblestone_slab end_stone_brick_slab smooth_sandstone_slab smooth_quartz_slab
            granite_slab andesite_slab red_nether_brick_slab polished_andesite_slab diorite_slab brick_wall prismarine_wall
            red_sandstone_wall mossy_stone_brick_wall granite_wall stone_brick_wall mud_brick_wall nether_brick_wall
            andesite_wall red_nether_brick_wall sandstone_wall end_stone_brick_wall diorite_wall scaffolding loom barrel smoker
            blast_furnace cartography_table fletching_table grindstone lectern smithing_table stonecutter bell lantern
            soul_lantern copper_lantern exposed_copper_lantern weathered_copper_lantern oxidized_copper_lantern
            waxed_copper_lantern waxed_exposed_copper_lantern waxed_weathered_copper_lantern waxed_oxidized_copper_lantern
            campfire soul_campfire warped_stem stripped_warped_stem warped_hyphae stripped_warped_hyphae warped_nylium
            warped_fungus warped_wart_block warped_roots nether_sprouts crimson_stem stripped_crimson_stem crimson_hyphae
            stripped_crimson_hyphae crimson_nylium crimson_fungus shroomlight weeping_vines twisting_vines crimson_roots
            crimson_planks warped_planks crimson_slab warped_slab crimson_pressure_plate warped_pressure_plate crimson_fence
            warped_fence crimson_trapdoor warped_trapdoor crimson_fence_gate warped_fence_gate crimson_stairs warped_stairs
            crimson_button warped_button crimson_door warped_door crimson_sign warped_sign structure_block jigsaw test_block
            test_instance_block composter target bee_nest beehive honey_block honeycomb_block netherite_block ancient_debris
            crying_obsidian respawn_anchor lodestone blackstone blackstone_stairs blackstone_wall blackstone_slab
            polished_blackstone polished_blackstone_bricks cracked_polished_blackstone_bricks chiseled_polished_blackstone
            polished_blackstone_brick_slab polished_blackstone_brick_stairs polished_blackstone_brick_wall gilded_blackstone
            polished_blackstone_stairs polished_blackstone_slab polished_blackstone_pressure_plate polished_blackstone_button
            polished_blackstone_wall chiseled_nether_bricks cracked_nether_bricks quartz_bricks candle white_candle
            orange_candle magenta_candle light_blue_candle yellow_candle lime_candle pink_candle gray_candle light_gray_candle
            cyan_candle purple_candle blue_candle brown_candle green_candle red_candle black_candle amethyst_block
            budding_amethyst amethyst_cluster large_amethyst_bud medium_amethyst_bud small_amethyst_bud tuff tuff_slab
            tuff_stairs tuff_wall polished_tuff polished_tuff_slab polished_tuff_stairs polished_tuff_wall chiseled_tuff
            tuff_bricks tuff_brick_slab tuff_brick_stairs tuff_brick_wall chiseled_tuff_bricks sulfur potent_sulfur sulfur_slab
            sulfur_stairs sulfur_wall polished_sulfur polished_sulfur_slab polished_sulfur_stairs polished_sulfur_wall
            sulfur_bricks sulfur_brick_slab sulfur_brick_stairs sulfur_brick_wall chiseled_sulfur cinnabar cinnabar_slab
            cinnabar_stairs cinnabar_wall polished_cinnabar polished_cinnabar_slab polished_cinnabar_stairs
            polished_cinnabar_wall cinnabar_bricks cinnabar_brick_slab cinnabar_brick_stairs cinnabar_brick_wall
            chiseled_cinnabar calcite tinted_glass sculk_sensor calibrated_sculk_sensor sculk sculk_vein sculk_catalyst
            sculk_shrieker copper_block exposed_copper weathered_copper oxidized_copper waxed_copper_block waxed_exposed_copper
            waxed_weathered_copper waxed_oxidized_copper copper_ore deepslate_copper_ore cut_copper exposed_cut_copper
            weathered_cut_copper oxidized_cut_copper waxed_cut_copper waxed_exposed_cut_copper waxed_weathered_cut_copper
            waxed_oxidized_cut_copper chiseled_copper exposed_chiseled_copper weathered_chiseled_copper oxidized_chiseled_copper
            waxed_chiseled_copper waxed_exposed_chiseled_copper waxed_weathered_chiseled_copper waxed_oxidized_chiseled_copper
            cut_copper_stairs exposed_cut_copper_stairs weathered_cut_copper_stairs oxidized_cut_copper_stairs
            waxed_cut_copper_stairs waxed_exposed_cut_copper_stairs waxed_weathered_cut_copper_stairs
            waxed_oxidized_cut_copper_stairs cut_copper_slab exposed_cut_copper_slab weathered_cut_copper_slab
            oxidized_cut_copper_slab waxed_cut_copper_slab waxed_exposed_cut_copper_slab waxed_weathered_cut_copper_slab
            waxed_oxidized_cut_copper_slab copper_door exposed_copper_door weathered_copper_door oxidized_copper_door
            waxed_copper_door waxed_exposed_copper_door waxed_weathered_copper_door waxed_oxidized_copper_door copper_trapdoor
            exposed_copper_trapdoor weathered_copper_trapdoor oxidized_copper_trapdoor waxed_copper_trapdoor
            waxed_exposed_copper_trapdoor waxed_weathered_copper_trapdoor waxed_oxidized_copper_trapdoor copper_grate
            exposed_copper_grate weathered_copper_grate oxidized_copper_grate waxed_copper_grate waxed_exposed_copper_grate
            waxed_weathered_copper_grate waxed_oxidized_copper_grate copper_bulb exposed_copper_bulb weathered_copper_bulb
            oxidized_copper_bulb waxed_copper_bulb waxed_exposed_copper_bulb waxed_weathered_copper_bulb
            waxed_oxidized_copper_bulb copper_chest exposed_copper_chest weathered_copper_chest oxidized_copper_chest
            waxed_copper_chest waxed_exposed_copper_chest waxed_weathered_copper_chest waxed_oxidized_copper_chest
            copper_golem_statue exposed_copper_golem_statue weathered_copper_golem_statue oxidized_copper_golem_statue
            waxed_copper_golem_statue waxed_exposed_copper_golem_statue waxed_weathered_copper_golem_statue
            waxed_oxidized_copper_golem_statue lightning_rod exposed_lightning_rod weathered_lightning_rod
            oxidized_lightning_rod waxed_lightning_rod waxed_exposed_lightning_rod waxed_weathered_lightning_rod
            waxed_oxidized_lightning_rod dripstone_block pointed_dripstone sulfur_spike spore_blossom azalea flowering_azalea
            moss_carpet pink_petals wildflowers leaf_litter moss_block big_dripleaf small_dripleaf hanging_roots rooted_dirt mud
            deepslate cobbled_deepslate cobbled_deepslate_stairs cobbled_deepslate_slab cobbled_deepslate_wall
            polished_deepslate polished_deepslate_stairs polished_deepslate_slab polished_deepslate_wall deepslate_tiles
            deepslate_tile_stairs deepslate_tile_slab deepslate_tile_wall deepslate_bricks deepslate_brick_stairs
            deepslate_brick_slab deepslate_brick_wall chiseled_deepslate cracked_deepslate_bricks cracked_deepslate_tiles
            infested_deepslate smooth_basalt raw_iron_block raw_copper_block raw_gold_block ochre_froglight verdant_froglight
            pearlescent_froglight frogspawn reinforced_deepslate decorated_pot crafter trial_spawner vault heavy_core
            pale_moss_block pale_moss_carpet pale_hanging_moss open_eyeblossom closed_eyeblossom firefly_bush
            """;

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
        List<String> items = List.of(ItemIds.VANILLA.trim().split("\\s+"));
        for (String id : MODERN.trim().split("\\s+")) {
            int index = items.indexOf(id);
            if (index < 0) throw new IllegalStateException(id + " has no item in ItemIds");
            // SMOOTH_SANDSTONE is the legacy 24:2, which is cut_sandstone in Java.
            put(id.equals("smooth_sandstone") ? "SMOOTH_SANDSTONE_BLOCK" : id.toUpperCase(Locale.ROOT), ItemIds.ITEM_BASE + index, id);
        }
    }

    private BlockIds() {
    }

    private static void add(String name, int id, int data, String modern) {
        put(name, encode(id, data), modern);
    }

    private static void put(String name, int code, String modern) {
        if (BY_NAME.containsKey(name) || CODE_BY_MODERN.containsKey("minecraft:" + modern)) throw new IllegalStateException("twice: " + name);
        BY_NAME.put(name, code);
        NAME_BY_CODE.put(code, name);
        MODERN_BY_CODE.put(code, "minecraft:" + modern);
        CODE_BY_MODERN.put("minecraft:" + modern, code);
    }

    public static int encode(int id, int data) {
        return id | data << 16;
    }

    /** The data value; 0 for a modern block, which has no legacy number. */
    public static int data(int code) {
        return code == UNKNOWN ? UNKNOWN : code >= ItemIds.ITEM_BASE ? 0 : code >>> 16;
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

    // The table is 26.3's on every Minecraft version (issue #29), as for items. The mod sets this to its block registry, and
    // the calls that name a block refuse one this version lacks, rather than act on air.
    private static volatile Predicate<String> inThisVersion = id -> true;

    /** Sets which modern block ids this Minecraft version has (the mod passes its block registry at start-up). */
    public static void setInThisVersion(Predicate<String> present) {
        inThisVersion = present;
    }

    /** Whether this Minecraft version has the block with this modern id. */
    public static boolean inThisVersion(String modernId) {
        return inThisVersion.test(modernId);
    }

    /** Every modern id in the table, for the GameTest that checks they all exist in the registry. */
    public static Collection<String> modernIds() {
        return Collections.unmodifiableCollection(MODERN_BY_CODE.values());
    }
}
