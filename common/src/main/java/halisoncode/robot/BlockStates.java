package halisoncode.robot;

import halisoncode.McCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The block state a code stands for (issue #512). Most codes are a block in its default state; the codes that
 * blocks.repeater, comparator and lever make carry a state in their data value:
 * <ul>
 *   <li>Repeater: bits 0 and 1 the compass direction the signal goes out (north 0, east 1, south 2, west 3), bits 2 and
 *   3 the delay minus one (1 to 4 redstone ticks).</li>
 *   <li>Comparator: bits 0 and 1 the direction as for the repeater, bit 2 subtract mode.</li>
 *   <li>Lever: 0 to 7, MakeCode's LeverPosition in the order of the old data values: under a block pointing east,
 *   on the side of a block facing east, west, south or north, on top of a block pointing south or east, under a block
 *   pointing south.</li>
 * </ul>
 */
public final class BlockStates {
    private static final Direction[] COMPASS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final AttachFace[] LEVER_FACE = {AttachFace.CEILING, AttachFace.WALL, AttachFace.WALL, AttachFace.WALL, AttachFace.WALL,
            AttachFace.FLOOR, AttachFace.FLOOR, AttachFace.CEILING};
    private static final Direction[] LEVER_FACING = {Direction.EAST, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH,
            Direction.SOUTH, Direction.EAST, Direction.SOUTH};

    private BlockStates() {
    }

    /**
     * The code a program sees for a block in the world (issue #29): the block's own entry; else the block its item places,
     * so a wall torch is a torch and a wall sign its sign; cave air is air. -1 when neither has an entry (fire, a potted
     * flower, a crop).
     */
    public static int code(BlockState state) {
        if (state.isAir()) return 0;
        int code = BlockIds.fromModern(McCompat.modernId(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()));
        if (code != BlockIds.UNKNOWN) return code;
        Item item = state.getBlock().asItem();
        return item == Items.AIR ? BlockIds.UNKNOWN : BlockIds.fromModern(McCompat.modernId(BuiltInRegistries.ITEM.getKey(item).toString()));
    }

    /** The state for a code that {@link BlockIds#toModern} knows. */
    public static BlockState of(int code) {
        if (code == 0) return Blocks.AIR.defaultBlockState();
        BlockState state = McCompat.block(Identifier.parse(BlockIds.toModern(code))).defaultBlockState();
        if (!BlockIds.hasState(code)) return state;
        int data = BlockIds.data(code);
        return switch (code & 0xFFFF) {
            // The game's repeater and comparator face their input: the signal leaves on the opposite side.
            case BlockIds.REPEATER -> state.setValue(BlockStateProperties.HORIZONTAL_FACING, COMPASS[data & 3].getOpposite())
                    .setValue(BlockStateProperties.DELAY, (data >> 2) + 1);
            case BlockIds.COMPARATOR -> state.setValue(BlockStateProperties.HORIZONTAL_FACING, COMPASS[data & 3].getOpposite())
                    .setValue(BlockStateProperties.MODE_COMPARATOR, (data & 4) != 0 ? ComparatorMode.SUBTRACT : ComparatorMode.COMPARE);
            case BlockIds.LEVER -> state.setValue(BlockStateProperties.ATTACH_FACE, LEVER_FACE[data])
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, LEVER_FACING[data]);
            default -> state;
        };
    }

    /**
     * Where a player would click to place {@code state} at pos: a lever on the face of the block it hangs on, every
     * other block on pos itself (a replaceable block such as air is replaced).
     */
    public static BlockHitResult click(BlockState state, BlockPos pos) {
        if (state.hasProperty(BlockStateProperties.ATTACH_FACE)) {
            Direction face = switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
                case FLOOR -> Direction.UP;
                case CEILING -> Direction.DOWN;
                case WALL -> state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            };
            BlockPos on = pos.relative(face.getOpposite());
            return new BlockHitResult(Vec3.atCenterOf(on).relative(face, 0.5), face, on, false);
        }
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }
}
