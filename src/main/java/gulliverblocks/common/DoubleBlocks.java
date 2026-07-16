package gulliverblocks.common;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Two-part blocks (doors, tall plants, beds) are TWO block states in vanilla —
 * a scaled item only carries one, so a scaled door came out "cut in half". This
 * derives the OTHER half + the direction it sits, generically (via the shared
 * DOUBLE_BLOCK_HALF / BED_PART properties, so modded doors/plants/beds work too),
 * so both halves can be placed as their own scaled structures.
 */
public final class DoubleBlocks {
    private DoubleBlocks() {}

    public record Secondary(BlockState state, Direction dir) {}

    /**
     * The secondary half of a two-part block and the direction it sits from the
     * primary, or null if {@code state} is not the base half of a double block.
     * Only expands from the base half (LOWER / FOOT) to avoid double-counting.
     */
    public static Secondary secondaryHalf(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            DoubleBlockHalf half = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            if (half != DoubleBlockHalf.LOWER) return null;
            return new Secondary(
                    state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, half.getOtherHalf()),
                    half.getDirectionToOther()); // LOWER -> UP
        }
        if (state.hasProperty(BlockStateProperties.BED_PART)
                && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            if (state.getValue(BlockStateProperties.BED_PART) != BedPart.FOOT) return null;
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING); // toward the head
            return new Secondary(state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD), facing);
        }
        return null;
    }

    /** Direction from THIS half to its partner (works for either half), or null
     *  if the state is not a two-part block — used to remove the paired half on
     *  break so a half never floats. */
    public static Direction pairDirection(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF).getDirectionToOther();
        }
        if (state.hasProperty(BlockStateProperties.BED_PART)
                && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            return state.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT
                    ? facing : facing.getOpposite();
        }
        return null;
    }

    /**
     * Copy every shared property (everything except the half discriminator) from
     * one half onto the other, so toggling one half of a scaled door/bed moves
     * BOTH (vanilla keeps the halves' OPEN/POWERED/OCCUPIED identical).
     */
    public static BlockState syncHalf(BlockState from, BlockState to) {
        if (from.getBlock() != to.getBlock()) return to;
        BlockState result = to;
        for (net.minecraft.world.level.block.state.properties.Property<?> p : from.getProperties()) {
            if (p == BlockStateProperties.DOUBLE_BLOCK_HALF || p == BlockStateProperties.BED_PART) continue;
            result = copyProperty(result, from, p);
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState copyProperty(
            BlockState to, BlockState from,
            net.minecraft.world.level.block.state.properties.Property<T> p) {
        return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to;
    }

    /** True if this state is the NON-base half (UPPER / HEAD) — used to suppress
     *  a duplicate item drop from the second structure. */
    public static boolean isSecondaryHalf(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER;
        }
        if (state.hasProperty(BlockStateProperties.BED_PART)) {
            return state.getValue(BlockStateProperties.BED_PART) != BedPart.FOOT;
        }
        return false;
    }
}
