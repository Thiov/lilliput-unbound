package gulliverblocks.lattice;

import gulliverblocks.block.LatticeMarkerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Set;

/**
 * Which block states can be cut into 8 octants that are themselves that
 * block (DESIGN.md 4, "Divisible blocks"): air, fluid sources, and full
 * cubes without a block entity whose properties don't describe an
 * orientation or a part. Everything else exists at any scale but can't be
 * split. Slab and stair octants (block families) come with the chisel (P4).
 */
public final class Divisibility {
    private static final Set<String> SHAPED = Set.of("facing", "rotation", "half", "type", "part", "shape", "face",
            "hinge", "attachment", "orientation", "north", "south", "east", "west", "up", "down");

    private Divisibility() {}

    public static boolean divisible(BlockState state) {
        if (state.isAir()) return true;
        if (state.getBlock() instanceof LatticeMarkerBlock) return false;
        if (state.hasBlockEntity()) return false;
        if (state.getBlock() instanceof LiquidBlock) return state.getFluidState().isSource();
        if (!state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return false;
        for (Property<?> p : state.getProperties()) {
            Class<?> type = p.getValueClass();
            if (type == Direction.class || type == FrontAndTop.class) return false;
            if (SHAPED.contains(p.getName())) return false;
        }
        return true;
    }
}
