package halisoncode;

import halisoncode.platform.Platform;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where players may build (issue #481), as Minecraft Education's Allow and Deny blocks: the nearest Allow or Deny block
 * below a position decides for players without building rights. Deny refuses, Allow allows, and with neither the
 * game rule halisoncode:protect_world decides (false, the default, allows).
 * <p>
 * A Border block anywhere in a column makes the whole column an invisible wall for players without building rights
 * (checked each tick: a player who steps into one is put back where they stood) and for their robots (a move into it
 * is blocked, and paths go around it). Allow, Deny and Border blocks are placed and broken only with building rights.
 * <p>
 * Checked where every block a player places or breaks goes through (BlockItem.place and
 * ServerPlayerGameMode.destroyBlock, see the mixins), so a robot's FakePlayer, which carries its owner's UUID, follows
 * its owner's rights. Not covered: explosions, pistons, fluids, fire and mobs.
 */
public final class BuildArea {
    /** The entity tag /halisoncode builder add gives a player. */
    public static final String BUILDER_TAG = "halisoncode_builder";

    /** Where each player without building rights last stood outside a Border column. */
    private static final Map<UUID, Safe> SAFE = new HashMap<>();

    private record Safe(Level level, int x, int z, Vec3 pos) {
    }

    private BuildArea() {
    }

    /** Whether {@code player} (or, for a robot's FakePlayer, its owner) has building rights. An offline owner has none. */
    public static boolean isBuilder(ServerPlayer player) {
        if (Platform.INSTANCE.isFakePlayer(player)) {
            ServerPlayer owner = player.level().getServer().getPlayerList().getPlayer(player.getUUID());
            return owner != null && owner != player && Permission.BUILDER.allows(owner);
        }
        return Permission.BUILDER.allows(player);
    }

    /** Whether {@code owner}'s robots may build at pos. */
    public static boolean robotMayBuild(ServerLevel level, UUID owner, BlockPos pos, Block placing) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player != null && Permission.BUILDER.allows(player)) return true;
        return mayBuild(level, pos, placing);
    }

    /**
     * Whether a player without building rights may place {@code placing} at pos (null: break the block there).
     * Builders are not asked: check {@link #isBuilder} first.
     */
    public static boolean mayBuild(Level level, BlockPos pos, Block placing) {
        if (placing != null ? isAreaBlock(placing) : isAreaBlock(level.getBlockState(pos).getBlock())) return false;
        Boolean column = column(level, pos);
        if (column != null) return column;
        return !(level instanceof ServerLevel server) || !HalisonCode.protectWorld(server.getServer());
    }

    /** True for an Allow column, false for a Deny column, null for neither: the nearest of the two below pos wins. */
    static Boolean column(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos at = pos.mutable();
        for (int y = pos.getY() - 1; y >= level.getMinY(); y--) {
            Block block = level.getBlockState(at.setY(y)).getBlock();
            if (block == HalisonCode.ALLOW.get()) return true;
            if (block == HalisonCode.DENY.get()) return false;
        }
        return null;
    }

    public static boolean isAreaBlock(Block block) {
        return block == HalisonCode.ALLOW.get() || block == HalisonCode.DENY.get() || block == HalisonCode.BORDER.get();
    }

    /** Whether a Border block stands anywhere in the column at x z. The caller checks that the column is loaded. */
    public static boolean isBorder(Level level, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, 0, z);
        Block border = HalisonCode.BORDER.get();
        for (int y = level.getMinY(), top = level.getMinY() + level.getHeight(); y < top; y++) {
            if (level.getBlockState(at.setY(y)).getBlock() == border) return true;
        }
        return false;
    }

    /** Whether {@code owner}'s robots may enter the column of pos: builders' robots pass Border columns. */
    public static boolean robotMayPass(ServerLevel level, UUID owner, BlockPos pos) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        return player != null && Permission.BUILDER.allows(player) || !isBorder(level, pos.getX(), pos.getZ());
    }

    /**
     * Puts each player without building rights who stepped into a Border column back where they last stood outside
     * one. Only a change of column is checked, so a Border block placed under a standing player keeps them until they
     * step out; a player too fast to stop in the column (more than a block a tick) passes a one block wide border.
     */
    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                UUID id = player.getUUID();
                if (Platform.INSTANCE.isFakePlayer(player) || player.isSpectator() || isBuilder(player)) {
                    SAFE.remove(id);
                    continue;
                }
                BlockPos feet = player.blockPosition();
                Safe safe = SAFE.get(id);
                boolean sameLevel = safe != null && safe.level() == level;
                if (sameLevel && safe.x() == feet.getX() && safe.z() == feet.getZ()) {
                    SAFE.put(id, new Safe(level, feet.getX(), feet.getZ(), player.position()));
                    continue;
                }
                if (level.isLoaded(feet) && isBorder(level, feet.getX(), feet.getZ())) {
                    // A player who arrives in a Border column with no safe place in this level (joined or teleported
                    // there) stays: there is nowhere to put them back.
                    if (sameLevel) {
                        player.teleportTo(safe.pos().x, safe.pos().y, safe.pos().z);
                        player.setDeltaMovement(Vec3.ZERO);
                        Messages.actionBar(player, Messages.of("message.halisoncode.area.border"));
                    }
                    continue;
                }
                SAFE.put(id, new Safe(level, feet.getX(), feet.getZ(), player.position()));
            }
        }
    }

    public static void playerLeft(ServerPlayer player) {
        SAFE.remove(player.getUUID());
    }

    public static void serverStopped() {
        SAFE.clear();
    }

    /**
     * The check the mixins call: true when {@code player} may not place {@code placing} at pos (null: break). A
     * refused player, never a robot's FakePlayer, is told above the hotbar.
     */
    public static boolean refuses(ServerPlayer player, Level level, BlockPos pos, Block placing) {
        if (isBuilder(player) || mayBuild(level, pos, placing)) return false;
        if (!Platform.INSTANCE.isFakePlayer(player)) {
            BlockState state = level.getBlockState(pos);
            Messages.actionBar(player, Messages.of(placing == null && isAreaBlock(state.getBlock()) || placing != null && isAreaBlock(placing)
                    ? "message.halisoncode.area.builder" : "message.halisoncode.area.denied"));
        }
        return true;
    }
}
