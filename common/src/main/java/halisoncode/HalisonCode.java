package halisoncode;

import halisoncode.log.Log;
import halisoncode.net.PlayerEvents;
import halisoncode.net.ServerRelay;
import halisoncode.platform.Platform;
import halisoncode.robot.BlockIds;
import halisoncode.robot.ItemIds;
import halisoncode.robot.RobotCamera;
import halisoncode.robot.RobotEntity;
import halisoncode.robot.RobotManager;
import halisoncode.robot.RobotMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.11 {
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}

/**
 * The loader-independent half of the mod (issue #186): registered content and the hooks each loader's entrypoint
 * calls from its own events. The values are suppliers so NeoForge can register them later; call get() in game only.
 */
public final class HalisonCode {
    public static final String MOD_ID = "halisoncode";
    public static final Log LOG = Log.of(MOD_ID);
    private static final Platform PLATFORM = Platform.INSTANCE;

    private static final ResourceKey<EntityType<?>> ROBOT_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "kintro"));
    // noSummon: a robot always needs an owner, so it is only created through /robot spawn. The name tag sits 1.7 up
    // (vanilla adds 0.5 to the attachment), clear of the 1.0 high robot model even seen from above, as from the follow camera.
    //? if >=1.21.2 {
    public static final Supplier<EntityType<RobotEntity>> ROBOT = PLATFORM.register(BuiltInRegistries.ENTITY_TYPE, ROBOT_KEY.identifier(),
            () -> EntityType.Builder.of(RobotEntity::new, MobCategory.MISC).noLootTable().noSummon().sized(0.8F, 1.0F).nameTagOffset(1.2F)
                    .clientTrackingRange(10).build(ROBOT_KEY));
    //?} else {
    /*// Before 1.21.2 there is no noLootTable (entity loot tables came later), and the type is built from the plain id.
    public static final Supplier<EntityType<RobotEntity>> ROBOT = PLATFORM.register(BuiltInRegistries.ENTITY_TYPE, ROBOT_KEY.location(),
            () -> EntityType.Builder.of(RobotEntity::new, MobCategory.MISC).noSummon().sized(0.8F, 1.0F).nameTagOffset(1.2F)
                    .clientTrackingRange(10).build(ROBOT_KEY.location().toString()));
    *///?}
    /** The robot's inventory screen (issue #67); the client registers RobotScreen for it. */
    public static final Supplier<MenuType<RobotMenu>> ROBOT_MENU = PLATFORM.register(BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath(MOD_ID, "robot"), () -> new MenuType<>(RobotMenu::new, FeatureFlags.VANILLA_SET));

    /**
     * Allow and Deny (issue #481): the nearest of them below a block decides whether players without building rights,
     * and their robots, may build or break it. Unbreakable in survival, never dropped, never pushed by a piston.
     */
    public static final Supplier<Block> ALLOW = areaBlock("allow", MapColor.COLOR_LIGHT_GREEN);
    public static final Supplier<Block> DENY = areaBlock("deny", MapColor.COLOR_RED);
    /** Border (issue #481): an invisible wall in its whole column for players without building rights and their robots. */
    public static final Supplier<Block> BORDER = areaBlock("border", MapColor.COLOR_BLACK);
    /** The mod's own creative tab, with the blocks above. */
    public static final Supplier<CreativeModeTab> TAB = PLATFORM.register(BuiltInRegistries.CREATIVE_MODE_TAB,
            Identifier.fromNamespaceAndPath(MOD_ID, "blocks"), () -> PLATFORM.creativeTab(Messages.of("itemGroup.halisoncode.blocks"),
                    () -> new net.minecraft.world.item.ItemStack(ALLOW.get()), List.of(ALLOW, DENY, BORDER)));

    private static Supplier<Block> areaBlock(String name, MapColor color) {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().mapColor(color).strength(-1.0F, 3600000.0F)
                .noLootTable().pushReaction(PushReaction.IMMOVEABLE).sound(SoundType.STONE);
        //? if >=1.21.2 {
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Supplier<Block> block = PLATFORM.register(BuiltInRegistries.BLOCK, id, () -> new Block(properties.setId(blockKey)));
        PLATFORM.register(BuiltInRegistries.ITEM, id, () -> new BlockItem(block.get(), new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
        //?} else {
        /*Supplier<Block> block = PLATFORM.register(BuiltInRegistries.BLOCK, id, () -> new Block(properties));
        PLATFORM.register(BuiltInRegistries.ITEM, id, () -> new BlockItem(block.get(), new Item.Properties()));
        *///?}
        return block;
    }

    //? if >=1.21.11 {
    /** Survival robots gather their own items; true lets every robot in the world get items free (setItem, building). */
    public static final Supplier<GameRule<Boolean>> FREE_ITEMS = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "free_items"), GameRuleCategory.MISC, false);
    /** Who may look through a robot's eyes (issue #175): off, owner (the owner and ops) or ops (ops only). */
    public static final Supplier<GameRule<RobotCamera.Mode>> ROBOT_CAMERA = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "robot_camera"), GameRuleCategory.MISC, RobotCamera.Mode.owner);
    /**
     * How many robots each player may have (issue #140): the default robot counts as one, so 1 (the default) means no
     * named robots. Lowering it never removes robots; it only stops new ones.
     */
    public static final Supplier<GameRule<Integer>> MAX_ROBOTS = PLATFORM.intRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "max_robots"), GameRuleCategory.MISC, 1, 1, 16);
    /**
     * False, the default: the game of the player who runs the world does not pause when its window loses focus (issue
     * #297), so nobody needs F3+P (fn+F3+P on many laptops) to go to the editor. True: as the player's own F3+P says.
     */
    public static final Supplier<GameRule<Boolean>> PAUSE_ON_LOST_FOCUS = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "pause_on_lost_focus"), GameRuleCategory.MISC, false);
    /**
     * True, the default: Halison Code works in this world. False (issue #482): programs stop and new runs, robot actions
     * and H are refused, so a world can keep the mod installed without using it. Robots stay where they are.
     */
    public static final Supplier<GameRule<Boolean>> ENABLED = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "enabled"), GameRuleCategory.MISC, true);
    /** True (issue #481): players without building rights build only in Allow columns, as in Education's immutable world. */
    public static final Supplier<GameRule<Boolean>> PROTECT_WORLD = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "protect_world"), GameRuleCategory.MISC, false);
    /** Who may use the call level of issue #507: changing blocks without a robot (docs/permission-levels.md). */
    public static final Supplier<GameRule<CallRule>> WORLD_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "world_calls"), GameRuleCategory.MISC, CallRule.builders);
    /** Who may use the call level of issue #507: spawning, changing or removing other entities (docs/permission-levels.md). */
    public static final Supplier<GameRule<CallRule>> ENTITY_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "entity_calls"), GameRuleCategory.MISC, CallRule.ops);
    /** Who may use the call level of issue #507: time, weather, game mode, game rules and experience (docs/permission-levels.md). */
    public static final Supplier<GameRule<CallRule>> GAME_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "game_calls"), GameRuleCategory.MISC, CallRule.ops);
    /** Who may use the call level of issue #507: running a minecraft command (docs/permission-levels.md). */
    public static final Supplier<GameRule<CallRule>> COMMAND_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "command_calls"), GameRuleCategory.MISC, CallRule.off);
    //?} else {
    /*// Before 1.21.11 game rules are GameRules keys named by a plain string; Halison Code keeps the 26.x names
    // (/gamerule halisoncode:free_items true). The enum rule's value type is the loader's (Fabric's EnumRule, Halison Code's
    // own value on NeoForge), so common reads it as its saved text (the constant name, as on 26.x).
    public static final Supplier<GameRules.Key<GameRules.BooleanValue>> FREE_ITEMS = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "free_items"), GameRules.Category.MISC, false);
    public static final Supplier<? extends GameRules.Key<?>> ROBOT_CAMERA = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "robot_camera"), GameRules.Category.MISC, RobotCamera.Mode.owner);
    public static final Supplier<GameRules.Key<GameRules.IntegerValue>> MAX_ROBOTS = PLATFORM.intRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "max_robots"), GameRules.Category.MISC, 1, 1, 16);
    public static final Supplier<GameRules.Key<GameRules.BooleanValue>> PAUSE_ON_LOST_FOCUS = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "pause_on_lost_focus"), GameRules.Category.MISC, false);
    public static final Supplier<GameRules.Key<GameRules.BooleanValue>> ENABLED = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "enabled"), GameRules.Category.MISC, true);
    public static final Supplier<GameRules.Key<GameRules.BooleanValue>> PROTECT_WORLD = PLATFORM.booleanRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "protect_world"), GameRules.Category.MISC, false);
    public static final Supplier<? extends GameRules.Key<?>> WORLD_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "world_calls"), GameRules.Category.MISC, CallRule.builders);
    public static final Supplier<? extends GameRules.Key<?>> ENTITY_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "entity_calls"), GameRules.Category.MISC, CallRule.ops);
    public static final Supplier<? extends GameRules.Key<?>> GAME_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "game_calls"), GameRules.Category.MISC, CallRule.ops);
    public static final Supplier<? extends GameRules.Key<?>> COMMAND_CALLS = PLATFORM.enumRule(
            Identifier.fromNamespaceAndPath(MOD_ID, "command_calls"), GameRules.Category.MISC, CallRule.off);
    *///?}

    /** The free_items game rule (issue #189: one read for every Minecraft version). */
    public static boolean freeItems(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(FREE_ITEMS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(FREE_ITEMS.get());
        *///?} else {
        /*return server.getGameRules().getBoolean(FREE_ITEMS.get());
        *///?}
    }

    /** What a program, the editor and the log are told while halisoncode:enabled is false (issue #482). */
    public static final String DISABLED = "Halison Code is switched off in this world (game rule halisoncode:enabled). An operator can switch it on.";

    /** The protect_world game rule (issue #481). */
    public static boolean protectWorld(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(PROTECT_WORLD.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(PROTECT_WORLD.get());
        *///?} else {
        /*return server.getGameRules().getBoolean(PROTECT_WORLD.get());
        *///?}
    }

    /** The enabled game rule (issue #482). */
    public static boolean enabled(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(ENABLED.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(ENABLED.get());
        *///?} else {
        /*return server.getGameRules().getBoolean(ENABLED.get());
        *///?}
    }

    /** The pause_on_lost_focus game rule (issue #297). */
    public static boolean pauseOnLostFocus(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(PAUSE_ON_LOST_FOCUS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(PAUSE_ON_LOST_FOCUS.get());
        *///?} else {
        /*return server.getGameRules().getBoolean(PAUSE_ON_LOST_FOCUS.get());
        *///?}
    }

    /** The max_robots game rule. */
    public static int maxRobots(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(MAX_ROBOTS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(MAX_ROBOTS.get());
        *///?} else {
        /*return server.getGameRules().getInt(MAX_ROBOTS.get());
        *///?}
    }

    /** The robot_camera game rule. */
    public static RobotCamera.Mode robotCamera(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(ROBOT_CAMERA.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(ROBOT_CAMERA.get());
        *///?} else {
        /*return RobotCamera.Mode.valueOf(server.getGameRules().getRule(ROBOT_CAMERA.get()).serialize());
        *///?}
    }

    /** The world_calls game rule (issue #507). */
    public static CallRule worldCalls(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(WORLD_CALLS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(WORLD_CALLS.get());
        *///?} else {
        /*return CallRule.valueOf(server.getGameRules().getRule(WORLD_CALLS.get()).serialize());
        *///?}
    }

    /** The entity_calls game rule (issue #507). */
    public static CallRule entityCalls(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(ENTITY_CALLS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(ENTITY_CALLS.get());
        *///?} else {
        /*return CallRule.valueOf(server.getGameRules().getRule(ENTITY_CALLS.get()).serialize());
        *///?}
    }

    /** The game_calls game rule (issue #507). */
    public static CallRule gameCalls(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(GAME_CALLS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(GAME_CALLS.get());
        *///?} else {
        /*return CallRule.valueOf(server.getGameRules().getRule(GAME_CALLS.get()).serialize());
        *///?}
    }

    /** The command_calls game rule (issue #507). */
    public static CallRule commandCalls(MinecraftServer server) {
        //? if >=26.1 {
        return server.getGameRules().get(COMMAND_CALLS.get());
        //?} else if >=1.21.11 {
        /*return server.overworld().getGameRules().get(COMMAND_CALLS.get());
        *///?} else {
        /*return CallRule.valueOf(server.getGameRules().getRule(COMMAND_CALLS.get()).serialize());
        *///?}
    }

    private HalisonCode() {
    }

    /** Called first by each loader's entrypoint: loading this class registers the content above. */
    public static void init() {
        ItemIds.setInThisVersion(id -> BuiltInRegistries.ITEM.containsKey(McCompat.itemId(id)));
        BlockIds.setInThisVersion(id -> BuiltInRegistries.BLOCK.containsKey(McCompat.itemId(id)));
        List<String> versions = new ArrayList<>();
        PLATFORM.versions().forEach((name, version) -> versions.add(name + " " + version));
        LOG.info("Starting with {}.", String.join(", ", versions));
    }

    // The hooks below run in the order the separate Fabric listeners ran before issue #186: robots, relay, camera.

    private static Limits limits;

    /** The server's limits (issue #52), read the first time a running server needs them. */
    public static Limits limits() {
        if (limits == null) limits = Limits.load(PLATFORM.configDir(), LOG);
        return limits;
    }

    /** For GameTests. */
    public static void setLimits(Limits set) {
        limits = set;
    }

    /** End of every server tick. */
    public static void serverTick(MinecraftServer server) {
        Log.tick();
        RobotManager.tick(server);
        ServerRelay.tick(server);
        RobotCamera.tick(server);
        BuildArea.tick(server);
    }

    public static void serverStopped() {
        limits = null;
        RobotManager.serverStopped();
        ServerRelay.serverStopped();
        RobotCamera.serverStopped();
        BuildArea.serverStopped();
    }

    public static void playerLeft(ServerPlayer player) {
        ServerRelay.playerLeft(player);
        RobotCamera.playerLeft(player);
        BuildArea.playerLeft(player);
    }

    /**
     * A chat line {@code player} typed (issue #27). True when their running program takes it as a chat command: the
     * loader must then not broadcast it. Never changes the line. Both loaders call this on the server thread (vanilla
     * runs the chat handler through server.execute); anything else is broadcast untouched.
     */
    public static boolean chat(ServerPlayer player, String text) {
        return player.level().getServer().isSameThread() && PlayerEvents.chat(player, text);
    }

    /** An entity died; a player's running program may listen for it. */
    public static void died(Entity entity) {
        if (entity instanceof ServerPlayer player) PlayerEvents.died(player);
    }

    /**
     * A player broke a block (issue #89). Both loaders call this only for a break that happened, never to change or
     * cancel it. Only a real player counts: the robot's FakePlayer carries its owner's UUID, and a client-side call
     * has no ServerPlayer.
     */
    public static void blockBroken(Player player, BlockState state) {
        if (player instanceof ServerPlayer p && !PLATFORM.isFakePlayer(p) && p.level().getServer().isSameThread()) PlayerEvents.blockBroken(p, state);
    }

    public static void entityLoaded(Entity entity, ServerLevel level) {
        RobotManager.entityLoaded(entity, level);
    }

    public static void entityUnloaded(Entity entity) {
        RobotManager.entityUnloaded(entity);
    }
}
