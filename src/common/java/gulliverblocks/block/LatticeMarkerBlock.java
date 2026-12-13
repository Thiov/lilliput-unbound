package gulliverblocks.block;

import gulliverblocks.seam.MarkerProps;
import gulliverblocks.seam.Seams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
//#if MC >= 1.21.2
import net.minecraft.world.level.redstone.Orientation;
//#else
//$$
//#endif
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The two structural markers of the lattice octree (DESIGN.md 3, 6.1, 6.2):
 * {@code split} stands where a cell's volume belongs to the next finer
 * lattice, {@code cover} where it belongs to a block of a coarser lattice.
 *
 * A marker presents exactly what is physically there: a split cell the
 * aggregate of its children, a cover the slice of its owner. Light opacity,
 * emission and fluid are state properties (kept current by the lattice world);
 * shapes, redstone signals and comparator output are computed from the cells
 * themselves ({@link Seams}). Markers are never drawn by the block renderer
 * (P1 draws the real content), can't be mined, pushed, blown up, flooded or
 * replaced, and only the octree writes them.
 */
public final class LatticeMarkerBlock extends Block implements net.minecraft.world.level.block.BucketPickup,
        net.minecraft.world.level.block.BonemealableBlock {
    public static final IntegerProperty OPACITY = IntegerProperty.create("opacity", 0, 15);
    public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);
    public static final IntegerProperty FLUID = IntegerProperty.create("fluid", 0, MarkerProps.FLUID_CODES - 1);

    private final boolean split;

    public LatticeMarkerBlock(Properties properties, boolean split) {
        super(properties);
        this.split = split;
        registerDefaultState(stateDefinition.any().setValue(OPACITY, 0).setValue(LIGHT, 0).setValue(FLUID, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPACITY, LIGHT, FLUID);
    }

    public boolean isSplit() {
        return split;
    }

    public static boolean is(BlockState state) {
        return state.getBlock() instanceof LatticeMarkerBlock;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Seams.shape(split, level, pos, context, Seams.Kind.OUTLINE);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Seams.shape(split, level, pos, context, Seams.Kind.COLLISION);
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Seams.shape(split, level, pos, CollisionContext.empty(), Seams.Kind.SUPPORT);
    }

    @Override
    protected VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Seams.shape(split, level, pos, CollisionContext.empty(), Seams.Kind.OUTLINE);
    }

    //#if MC >= 1.21.2
    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return state.getValue(OPACITY) == 0;
    }

    @Override
    protected int getLightDampening(BlockState state) {
        return state.getValue(OPACITY);
    }
    //#else
    //$$ @Override
    //$$ protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
    //$$     return state.getValue(OPACITY) == 0;
    //$$ }
    //$$
    //$$ @Override
    //$$ protected int getLightDampening(BlockState state, BlockGetter level, BlockPos pos) {
    //$$     return state.getValue(OPACITY);
    //$$ }
    //#endif

    @Override
    protected FluidState getFluidState(BlockState state) {
        return MarkerProps.decode(state.getValue(FLUID));
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return Seams.signal(split, level, pos, direction, false);
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return Seams.signal(split, level, pos, direction, true);
    }

    /** Dust connects only where the touching face offers a connection (D332). */
    //#if MC >= 26.3 && !FORGE
    @Override
    protected boolean shouldRedstoneWireConnectTo(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return gulliverblocks.seam.SeamRedstone.wireConnects(split, level, pos, direction);
    }
    //#elif NEOFORGE || FORGE
    //$$ @Override
    //$$ public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
    //$$     return gulliverblocks.seam.SeamRedstone.wireConnects(split, level, pos, direction);
    //$$ }
    //#else
    //$$ /** Before 26.3 vanilla's dust asks a static method without the level: MixinWireStepR8R asks this (D409). */
    //$$ public boolean wireConnects(BlockGetter level, BlockPos pos, @Nullable Direction direction) {
    //$$     return gulliverblocks.seam.SeamRedstone.wireConnects(split, level, pos, direction);
    //$$ }
    //#endif

    /**
     * No analog output of their own: a comparator facing a marker keeps its redstone input and reads the
     * containers on the face it touches through SeamRedstone.comparatorInput (D334).
     */
    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return false;
    }

    //#if MC >= 1.21.2
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return Seams.analog(split, level, pos, direction);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
        Seams.neighborChanged(split, level, pos, block, orientation);
        gulliverblocks.matter.FluidMatter.wake(level, pos, state);
    }
    //#else
    //$$ // (no analog output before 1.21.2 either: hasAnalogOutputSignal is false, vanilla never asks)
    //$$
    //$$ @Override
    //$$ protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean movedByPiston) {
    //$$     Seams.neighborChanged(split, level, pos, block, from);
    //$$     gulliverblocks.matter.FluidMatter.wake(level, pos, state);
    //$$ }
    //#endif

    /**
     * The shape port (6.3): the finer blocks on the face of a split cell see the coarse neighbour that changed
     * (D350); a cover's owner sees the finer neighbour that changed on its surface (D371).
     */
    //#if MC >= 1.21.2
    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level, net.minecraft.world.level.ScheduledTickAccess ticks,
                                     BlockPos pos, Direction directionToNeighbour, BlockPos neighbourPos, BlockState neighbourState,
                                     net.minecraft.util.RandomSource random) {
    //#else
    //$$ @Override
    //$$ protected BlockState updateShape(BlockState state, Direction directionToNeighbour, BlockState neighbourState, net.minecraft.world.level.LevelAccessor level,
    //$$                                  BlockPos pos, BlockPos neighbourPos) {
    //#endif
        if (split) gulliverblocks.family.ShapePort.forward(level, pos, directionToNeighbour, neighbourState);
        else gulliverblocks.seam.SeamRedstone.coverShapeChanged(level, pos, directionToNeighbour, neighbourState);
        return state;
    }

    /** Contact effects across scales (D368): the finer blocks a split cell holds, or a cover's owner, act on the body. */
    //#if MC >= 1.21.2
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.Entity entity,
                                net.minecraft.world.entity.InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        gulliverblocks.family.Contact.inside(level, pos, entity, effectApplier, isPrecise);
    }
    //#else
    //$$ @Override
    //$$ protected void entityInside(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
    //$$     gulliverblocks.family.Contact.inside(level, pos, entity);
    //$$ }
    //#endif

    /** A cover of a replaceable block (short grass, one snow layer) is replaced like it, across scales (D369). */
    @Override
    protected boolean canBeReplaced(BlockState state, net.minecraft.world.item.context.BlockPlaceContext context) {
        return gulliverblocks.family.Replace.marker(split, state, context);
    }

    /** A fine bucket or dispenser takes fluid from the coarser source this cover slices (DESIGN.md 6.5, P5). */
    //#if MC >= 1.21.2
    @Override
    public net.minecraft.world.item.ItemStack pickupBlock(net.minecraft.world.entity.@Nullable LivingEntity user,
                                                          net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
    //#else
    //$$ @Override
    //#if MC >= 1.20.5
    //$$ public net.minecraft.world.item.ItemStack pickupBlock(net.minecraft.world.entity.player.@Nullable Player user,
    //#else
    //$$ public net.minecraft.world.item.ItemStack pickupBlock(
    //#endif
    //$$                                                       net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
    //#endif
        return gulliverblocks.matter.FluidMatter.pickup(level, pos, state);
    }

    @Override
    public java.util.Optional<net.minecraft.sounds.SoundEvent> getPickupSound() {
        return java.util.Optional.empty();
    }

    /** A finer bone meal on the coarser plant this cover slices: applies with chance x 8^(-gap) (Appendix B, P5). */
    //#if MC >= 26.3
    @Override
    public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state,
                                         net.minecraft.world.level.block.BonemealSource source) {
        return gulliverblocks.matter.Escalation.bonemealTarget(level, pos, state, source);
    }

    @Override
    public boolean isBonemealSuccess(Level level, net.minecraft.util.RandomSource random, BlockPos pos, BlockState state,
                                     net.minecraft.world.level.block.BonemealSource source) {
        return gulliverblocks.matter.Escalation.bonemealSuccess(level, random, pos, state, source);
    }

    @Override
    public void performBonemeal(net.minecraft.server.level.ServerLevel level, net.minecraft.util.RandomSource random, BlockPos pos, BlockState state,
                                net.minecraft.world.level.block.BonemealSource source) {
        gulliverblocks.matter.Escalation.bonemeal(level, random, pos, state, source);
    }
    //#else
    //$$ @Override
    //#if MC >= 1.20.5
    //$$ public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
    //#else
    //$$ public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state, boolean clientSide) {
    //#endif
    //$$     return gulliverblocks.matter.Escalation.bonemealTarget(level, pos, state);
    //$$ }
    //$$
    //$$ @Override
    //$$ public boolean isBonemealSuccess(Level level, net.minecraft.util.RandomSource random, BlockPos pos, BlockState state) {
    //$$     return gulliverblocks.matter.Escalation.bonemealSuccess(level, random, pos, state);
    //$$ }
    //$$
    //$$ @Override
    //$$ public void performBonemeal(net.minecraft.server.level.ServerLevel level, net.minecraft.util.RandomSource random, BlockPos pos, BlockState state) {
    //$$     gulliverblocks.matter.Escalation.bonemeal(level, random, pos, state);
    //$$ }
    //#endif
}
