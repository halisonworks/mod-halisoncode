package halisoncode;

import halisoncode.platform.Platform;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a permission mod can allow or refuse each player (issue #51), as {@code halisoncode.robot} and so on. The default is
 * Halison Code's own rule; it stands when there is no permission mod, or it says nothing about the player.
 */
public enum Permission {
    /** /robot commands, and programs that use a robot. */
    ROBOT(player -> true),
    /** The calls that build many blocks: blocks.place, blocks.fill, the shapes and the maze. */
    BUILD(player -> true),
    /** Items without gathering them: setItem, /robot give and building without items. */
    FREE_ITEMS(player -> player.isCreative() || HalisonCode.freeItems(player.level().getServer())),
    /** player.teleport, as /tp would allow it. */
    TELEPORT(player -> McCompat.isSingleplayerOwner(player) || McCompat.isGamemaster(player)),
    /**
     * Building rights (issue #481): building in a Deny column and outside Allow columns in a protected world, and
     * placing or breaking Allow and Deny blocks. Ops, and players an op made builders with /halisoncode builder add.
     */
    BUILDER(player -> McCompat.isGamemaster(player) || McCompat.tags(player).contains(BuildArea.BUILDER_TAG)),
    // The call levels of issue #507 (docs/permission-levels.md). The robot level is ROBOT above.
    /** Messages, titles and events for the player who runs the program, and nobody else. */
    PLAYER(player -> true),
    /** Changing blocks without a robot. */
    WORLD("world", "world_calls", HalisonCode::worldCalls),
    /** Spawning, changing or removing other entities. */
    ENTITIES("entities", "entity_calls", HalisonCode::entityCalls),
    /** Time, weather, game mode, game rules and experience. */
    GAME("game", "game_calls", HalisonCode::gameCalls),
    /** Running a Minecraft command. */
    COMMANDS("commands", "command_calls", HalisonCode::commandCalls);

    private final Predicate<ServerPlayer> byDefault;
    private final String level, gameRule;
    private final Function<MinecraftServer, CallRule> rule;

    Permission(Predicate<ServerPlayer> byDefault) {
        this.byDefault = byDefault;
        this.level = null;
        this.gameRule = null;
        this.rule = null;
    }

    /** A call level with its own game rule: the rule is the default, and off refuses even what a permission mod allows. */
    Permission(String level, String gameRule, Function<MinecraftServer, CallRule> rule) {
        this.byDefault = player -> rule.apply(player.level().getServer()).allows(player);
        this.level = level;
        this.gameRule = gameRule;
        this.rule = rule;
    }

    /** The last part of the name, for example {@code free_items}. */
    public String path() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The whole name, for example {@code halisoncode.free_items}. */
    public String node() {
        return HalisonCode.MOD_ID + "." + path();
    }

    public boolean byDefault(ServerPlayer player) {
        return byDefault.test(player);
    }

    public boolean allows(ServerPlayer player) {
        if (rule != null && rule.apply(player.level().getServer()) == CallRule.off) return false;
        return Platform.INSTANCE.allows(player, this);
    }

    /** What the robot log says when {@code call} is refused, with what to do next. */
    public String refusal(String call) {
        if (level == null) return call + " needs the permission " + node();
        return call + " needs the level " + level + ": ask an operator, or see /gamerule " + HalisonCode.MOD_ID + ":" + gameRule;
    }
}
