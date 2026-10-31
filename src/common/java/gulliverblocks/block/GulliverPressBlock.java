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
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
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
    /** Ticks per pressed item. */
    public static final int PERIOD = 20;

    public GulliverPressBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SHRINK, true).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHRINK, POWERED);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) level.setBlock(pos, state.cycle(SHRINK), Block.UPDATE_ALL);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moved) {
        boolean powered = level.hasNeighborSignal(pos);
        if (powered == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
        if (powered) level.scheduleTick(pos, this, PERIOD);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(POWERED)) return;
        press(level, pos, state);
        level.scheduleTick(pos, this, PERIOD);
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
