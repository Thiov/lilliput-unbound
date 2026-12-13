package gulliverblocks.block;

import gulliverblocks.item.Press;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
//#if MC >= 1.21.2
import net.minecraft.world.level.redstone.Orientation;
//#else
//$$
//#endif
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Gulliver Press (DESIGN.md 11.4): while powered by redstone it presses
 * the items lying on top of it, one per second, at constant volume: in
 * "shrink" mode one item becomes 8 items one lattice smaller, in "grow"
 * mode 8 items become one a lattice bigger. Using it switches the mode.
 * The results come out of its front.
 */
public final class GulliverPressBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty SHRINK = BooleanProperty.create("shrink");
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** The ram is down on the plate (D302): for {@link #STAMP} ticks after each press. */
    public static final BooleanProperty STAMPING = BooleanProperty.create("stamping");
    /** Ticks the ram stays down. */
    public static final int STAMP = 4;
    /** The outline: the block and the arch over its plate (columns and crossbeam), arch left-right of the front. */
    private static final VoxelShape OUTLINE_NS = Shapes.or(Shapes.block(), Block.box(0, 16, 6, 2, 30, 10), Block.box(14, 16, 6, 16, 30, 10),
            Block.box(0, 28, 5, 16, 31, 11));
    private static final VoxelShape OUTLINE_EW = Shapes.or(Shapes.block(), Block.box(6, 16, 0, 10, 30, 2), Block.box(6, 16, 14, 10, 30, 16),
            Block.box(5, 28, 0, 11, 31, 16));
    /** Ticks per pressed item. */
    public static final int PERIOD = 20;

    //#if MC < 26.3 && MC >= 1.20.5
    //$$ public static final com.mojang.serialization.MapCodec<GulliverPressBlock> CODEC = simpleCodec(GulliverPressBlock::new);
    //$$
    //$$ @Override
    //$$ protected com.mojang.serialization.MapCodec<GulliverPressBlock> codec() {
    //$$     return CODEC;
    //$$ }
    //$$
    //#endif
    public GulliverPressBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SHRINK, true).setValue(POWERED, false)
                .setValue(STAMPING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHRINK, POWERED, STAMPING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? OUTLINE_NS : OUTLINE_EW;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // items rest on the plate: the arch is only drawn and outlined
        return Shapes.block();
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    //#if MC >= 1.20.5
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
    //#else
    //$$ public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
    //#endif
        if (!level.isClientSide()) level.setBlock(pos, state.cycle(SHRINK), Block.UPDATE_ALL);
        return InteractionResult.SUCCESS;
    }

    @Override
    //#if MC >= 1.21.2
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moved) {
    //#else
    //$$ protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
    //#endif
        boolean powered = level.hasNeighborSignal(pos);
        if (powered == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
        if (powered) level.scheduleTick(pos, this, PERIOD);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(STAMPING)) {
            // the ram goes back up; the next press comes a period after the last
            level.setBlock(pos, state.setValue(STAMPING, false), Block.UPDATE_CLIENTS);
            if (state.getValue(POWERED)) level.scheduleTick(pos, this, PERIOD - STAMP);
            return;
        }
        if (!state.getValue(POWERED)) return;
        if (press(level, pos, state)) {
            // the ram stamps down (D302): a hiss and a thunk, a puff over the plate
            level.setBlock(pos, state.setValue(STAMPING, true), Block.UPDATE_CLIENTS);
            level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.35F, 1.5F);
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.12F, 1.8F);
            level.sendParticles(ParticleTypes.POOF, pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D, 5, 0.2D, 0.02D, 0.2D, 0.01D);
            level.scheduleTick(pos, this, STAMP);
        } else {
            level.scheduleTick(pos, this, PERIOD);
        }
    }

    /** One press: converts one item (or 8 in grow mode) lying on top; returns whether anything was pressed. */
    public static boolean press(ServerLevel level, BlockPos pos, BlockState state) {
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos.above()), e -> e.isAlive() && !e.getItem().isEmpty());
        List<ItemStack> out = new ArrayList<>();
        if (state.getValue(SHRINK)) {
            for (ItemEntity e : items) {
                if (!Press.canShrink(e.getItem())) continue;
                out.addAll(Press.shrink(e.getItem()));
                take(e, 1);
                break;
            }
        } else {
            for (ItemEntity e : items) {
                ItemStack s = e.getItem();
                if (!Press.canGrow(s)) continue;
                List<ItemEntity> used = new ArrayList<>();
                List<ItemStack> eight = new ArrayList<>();
                int n = 0;
                for (ItemEntity o : items) {
                    if (n >= 8) break;
                    ItemStack os = o.getItem();
                    if (os.getItem() != s.getItem()) continue;
                    int take = Math.min(8 - n, os.getCount());
                    eight.add(os.copyWithCount(take));
                    used.add(o);
                    n += take;
                }
                ItemStack big = n == 8 ? Press.grow(eight) : null;
                if (big == null) continue;
                int left = 8;
                for (ItemEntity o : used) {
                    int take = Math.min(left, o.getItem().getCount());
                    take(o, take);
                    left -= take;
                }
                out.add(big);
                break;
            }
        }
        if (out.isEmpty()) return false;
        Direction front = state.getValue(FACING);
        double x = pos.getX() + 0.5D + front.getStepX() * 0.7D, y = pos.getY() + 0.3D, z = pos.getZ() + 0.5D + front.getStepZ() * 0.7D;
        for (ItemStack s : out) {
            ItemEntity e = new ItemEntity(level, x, y, z, s, front.getStepX() * 0.1D, 0.05D, front.getStepZ() * 0.1D);
            e.setDefaultPickUpDelay();
            level.addFreshEntity(e);
        }
        return true;
    }

    private static void take(ItemEntity e, int n) {
        ItemStack s = e.getItem().copy();
        s.shrink(n);
        if (s.isEmpty()) e.discard();
        else e.setItem(s);
    }
}
