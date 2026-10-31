package gulliverblocks.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The two structural markers of the lattice octree (DESIGN.md 3, 6.1, 6.2):
 * {@code split} stands where a cell's volume belongs to the next finer
 * lattice, {@code cover} where it belongs to a block of a coarser lattice.
 *
 * P0 gives them no shape or look of their own: they are invisible, can't be
 * targeted, mined, pushed, blown up, flooded or replaced, and only the
 * octree writes them. P2 adds the slice/aggregate properties that make them
 * present what is really there (collision, sturdy faces, light, fluids).
 */
public final class LatticeMarkerBlock extends Block {
    public LatticeMarkerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    public static boolean is(BlockState state) {
        return state.getBlock() instanceof LatticeMarkerBlock;
    }
}
