package halisoncode;

import net.minecraft.server.level.ServerPlayer;

/**
 * The value of a call level's game rule (issue #507, docs/permission-levels.md): who may use the calls of that level
 * when no permission mod says otherwise. Lowercase because the loaders' enum rules use the constant names as values.
 */
public enum CallRule {
    everybody, builders, ops, off;

    /** What the rule allows the player without a permission mod. */
    public boolean allows(ServerPlayer player) {
        return switch (this) {
            case everybody -> true;
            case builders -> Permission.BUILDER.byDefault(player);
            case ops -> McCompat.isGamemaster(player);
            case off -> false;
        };
    }
}
