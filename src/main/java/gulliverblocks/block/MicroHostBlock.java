package gulliverblocks.block;

import com.mojang.serialization.MapCodec;
import gulliverblocks.common.EntryWriteGuard;
import gulliverblocks.common.MicroEntry;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.item.ScaledBlockItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The host cell for sub-1-scale blocks and micro fluids. One of these
 * exists per world position that contains anything scaled-down; all
 * lookups delegate to the MicroHostBlockEntity's entries so ANY block
 * from ANY mod keeps its shape, signal, tick behavior, drops and menus
 * at 1/8, 1/4 or 1/2 scale.
 */
public class MicroHostBlock extends Block implements EntityBlock {

    public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);
    public static final MapCodec<MicroHostBlock> CODEC = simpleCodec(MicroHostBlock::new);

    public MicroHostBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIGHT, 0));
    }

    @Override
    public MapCodec<? extends MicroHostBlock> codec() {
        return CODEC;
    }

    @Override
    public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT);
    }

    public static MicroHostBlockEntity host(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MicroHostBlockEntity be ? be : null;
    }

    // ------------------------------------------------------------ block entity

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MicroHostBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == gulliverblocks.init.GBBlockEntities.MICRO_HOST
                ? (lvl, pos, st, be) -> MicroHostBlockEntity.serverTick(lvl, pos, st, (MicroHostBlockEntity) be)
                : null;
    }

    // ------------------------------------------------------------ shapes

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null || be.entries.isEmpty()) {
            return be != null && be.hasFluid() ? Shapes.empty() : Shapes.block();
        }
        VoxelShape shape = Shapes.empty();
        for (MicroEntry e : be.entries) {
            shape = Shapes.or(shape, e.shape(level, pos));
        }
        return shape.isEmpty() ? Shapes.box(0, 0, 0, 1, 0.01, 1) : shape;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                        CollisionContext context) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return Shapes.empty();
        VoxelShape shape = Shapes.empty();
        for (MicroEntry e : be.entries) {
            shape = Shapes.or(shape, e.collisionShape(level, pos));
        }
        return shape;
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state) {
        return Shapes.empty();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    // ------------------------------------------------------------ mining

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null || be.entries.isEmpty()) return 1.0F; // fluid-only: instant
        MicroEntry target = targetEntry(be, player);
        if (target == null) target = be.entries.get(0);
        float base = target.state.getDestroyProgress(player, level, pos);
        return base * ScaleMath.destroyProgressFactor(target.scale());
    }

    /** The entry under the player's crosshair. */
    public static MicroEntry targetEntry(MicroHostBlockEntity be, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange() + 1.0));
        return be.entryAlongRay(eye, end);
    }

    // ------------------------------------------------------------ interaction

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return InteractionResult.PASS;
        MicroEntry e = entryFromHit(be, pos, hit);
        if (e == null) return InteractionResult.PASS;

        // 1) let the contained block handle it (crafting table & friends)
        InteractionResult[] result = {InteractionResult.PASS};
        EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                result[0] = e.state.useWithoutItem(level, player, hit));
        if (result[0].consumesAction()) return result[0];

        // 2) container/menu guests (chest, furnace, barrel...)
        if (!level.isClientSide()) {
            BlockEntity guest = be.guestFor(e);
            if (guest instanceof MenuProvider menu) {
                player.openMenu(menu);
                return InteractionResult.SUCCESS;
            }
        } else if (be.guestFor(e) instanceof MenuProvider) {
            return InteractionResult.SUCCESS;
        }
        return result[0];
    }

    @Override
    public InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                       Player player, InteractionHand hand, BlockHitResult hit) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return InteractionResult.PASS;
        if (stack.getItem() instanceof gulliverblocks.item.ResizingWandItem
                || stack.getItem() instanceof ScaledBlockItem) {
            return InteractionResult.PASS; // our items handle hosts themselves
        }
        MicroEntry e = entryFromHit(be, pos, hit);
        if (e == null) return InteractionResult.PASS;
        InteractionResult[] result = {InteractionResult.PASS};
        EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                result[0] = e.state.useItemOn(stack, level, player, hand, hit));
        return result[0];
    }

    private static MicroEntry entryFromHit(MicroHostBlockEntity be, BlockPos pos, BlockHitResult hit) {
        Vec3 inward = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i())
                .scale(1.0E-4));
        MicroEntry e = be.entryAt(inward.subtract(pos.getX(), pos.getY(), pos.getZ()));
        if (e == null && !be.entries.isEmpty()) e = be.entries.get(0);
        return e;
    }

    // ------------------------------------------------------------ redstone

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return 0;
        int signal = 0;
        for (MicroEntry e : be.entries) {
            signal = Math.max(signal, e.state.getSignal(level, pos, dir));
        }
        return signal;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return 0;
        int signal = 0;
        for (MicroEntry e : be.entries) {
            signal = Math.max(signal, e.state.getDirectSignal(level, pos, dir));
        }
        return signal;
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                Orientation orientation, boolean movedByPiston) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null || level.isClientSide()) return;
        for (MicroEntry e : List.copyOf(be.entries)) {
            try {
                EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                        e.state.handleNeighborChanged(level, pos, neighborBlock, orientation, movedByPiston));
            } catch (Exception ignored) {
            }
        }
    }

    // ------------------------------------------------------------ ticks

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        MicroHostBlockEntity be = host(level, pos);
        if (be != null) be.forwardRandomTick(level, random);
    }

    // ------------------------------------------------------------ inside effects

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                             InsideBlockEffectApplier applier, boolean flag) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return;
        AABB bb = entity.getBoundingBox();
        for (MicroEntry e : List.copyOf(be.entries)) {
            if (bb.intersects(e.localBounds().move(pos))) {
                try {
                    EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                            e.state.entityInside(level, pos, entity, applier, flag));
                } catch (Exception ignored) {
                }
            }
        }
        gulliverblocks.common.MicroFluidEffects.apply(be, entity);
    }

    // ------------------------------------------------------------ drops & removal

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>();
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof MicroHostBlockEntity host) {
            for (MicroEntry e : host.entries) {
                drops.add(ScaledBlockItem.of(e.state.getBlock(), e.step()));
            }
        }
        return drops;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state,
                                          boolean includeData) {
        MicroHostBlockEntity be = host(level, pos);
        if (be != null && !be.entries.isEmpty()) {
            MicroEntry e = be.entries.get(0);
            return ScaledBlockItem.of(e.state.getBlock(), e.step());
        }
        return ItemStack.EMPTY;
    }
}
