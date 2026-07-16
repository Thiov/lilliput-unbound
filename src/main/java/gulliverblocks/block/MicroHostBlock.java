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
public class MicroHostBlock extends Block
        implements EntityBlock, net.minecraft.world.level.block.BonemealableBlock {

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
        if (type != gulliverblocks.init.GBBlockEntities.MICRO_HOST) return null;
        // client ticker too, so guest block entities animate (a scaled chest lid)
        return level.isClientSide()
                ? (lvl, pos, st, be) -> MicroHostBlockEntity.clientTick(lvl, pos, st, (MicroHostBlockEntity) be)
                : (lvl, pos, st, be) -> MicroHostBlockEntity.serverTick(lvl, pos, st, (MicroHostBlockEntity) be);
    }

    // ------------------------------------------------------------ shapes

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return Shapes.block();
        if (be.isEmpty()) return Shapes.block();
        // includes a targetable outline over fluid voxels so a fluid-only
        // host can still be crosshaired / broken / resized.
        return be.outlineShape();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                        CollisionContext context) {
        MicroHostBlockEntity be = host(level, pos);
        return be == null ? Shapes.empty() : be.collisionShape(context);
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
        // fluid-only host: unbreakable, like real water (0 = mining never completes)
        if (be == null || be.entries.isEmpty()) return 0.0F;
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

        // 1) container/menu guests FIRST (chest, furnace, barrel...). Their
        // block's useWithoutItem looks up the BE at the world pos, finds OUR
        // host instead of itself, opens nothing yet still returns SUCCESS
        // unconditionally — so forwarding first would swallow the click and
        // the guest menu could never open. Open the guest's own menu here.
        if (be.guestFor(e) instanceof MenuProvider) {
            if (!level.isClientSide()) {
                player.openMenu((MenuProvider) be.guestFor(e));
            }
            return InteractionResult.SUCCESS;
        }

        // 2) otherwise let the contained block handle it (crafting table &
        // friends use a SimpleMenuProvider, not the BE, so forwarding works)
        InteractionResult[] result = {InteractionResult.PASS};
        EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                result[0] = e.state.useWithoutItem(level, player, hit));
        be.syncDoublePair(e); // a door/bed toggles BOTH halves, not just this one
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
        if (stack.getItem() instanceof net.minecraft.world.item.BoneMealItem) {
            // remember which entry the crosshair is on, then let vanilla
            // BoneMealItem.useOn drive our BonemealableBlock methods (+ particles).
            be.pendingBonemeal = entryFromHit(be, pos, hit);
            return InteractionResult.PASS;
        }
        MicroEntry e = entryFromHit(be, pos, hit);
        if (e == null) return InteractionResult.PASS;
        boolean tnt = e.state.getBlock() instanceof net.minecraft.world.level.block.TntBlock;
        if (tnt) pushTntContext(pos, e); // scale a flint&steel/fire-charge ignite
        InteractionResult[] result = {InteractionResult.PASS};
        try {
            EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                    result[0] = e.state.useItemOn(stack, level, player, hand, hit));
        } finally {
            if (tnt) gulliverblocks.common.TntSpawnContext.clear();
        }
        return result[0];
    }

    // ------------------------------------------------------------ TNT detonation

    /** A nearby explosion re-primes contained TNT at its own scale (chain
     *  detonation) instead of just deleting it with the host. */
    @Override
    public void onExplosionHit(BlockState state, ServerLevel level, BlockPos pos,
                               net.minecraft.world.level.Explosion explosion,
                               java.util.function.BiConsumer<ItemStack, BlockPos> drops) {
        MicroHostBlockEntity be = host(level, pos);
        if (be != null) {
            for (MicroEntry e : List.copyOf(be.entries)) {
                if (!(e.state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) continue;
                gulliverblocks.common.TntSpawnContext.spawnScaledTnt(level, entryCenter(pos, e),
                        e.scale(), gulliverblocks.common.TntSpawnContext.chainFuse(level.getRandom()),
                        explosion.getIndirectSourceEntity());
            }
        }
        super.onExplosionHit(state, level, pos, explosion, drops);
    }

    /** A flaming arrow lights a scaled TNT, at its scale. */
    @Override
    public void onProjectileHit(Level level, BlockState state, BlockHitResult hit,
                                net.minecraft.world.entity.projectile.Projectile projectile) {
        if (level instanceof ServerLevel server && projectile.isOnFire()) {
            MicroHostBlockEntity be = host(level, hit.getBlockPos());
            if (be != null) {
                BlockPos pos = hit.getBlockPos();
                for (MicroEntry e : List.copyOf(be.entries)) {
                    if (!(e.state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) continue;
                    gulliverblocks.common.TntSpawnContext.spawnScaledTnt(server, entryCenter(pos, e),
                            e.scale(), 80,
                            net.minecraft.world.level.Explosion.getIndirectSourceEntity(projectile));
                    be.removeEntry(e, false);
                }
                if (be.isEmpty()) level.removeBlock(pos, false);
            }
        }
        super.onProjectileHit(level, state, hit, projectile);
    }

    /** Foot-centre of an entry in world coords (feet at its bottom). */
    private static Vec3 entryCenter(BlockPos pos, MicroEntry e) {
        double u = 1.0 / ScaleMath.GRID;
        return new Vec3(pos.getX() + (e.x + e.size / 2.0) * u,
                pos.getY() + e.y * u,
                pos.getZ() + (e.z + e.size / 2.0) * u);
    }

    /** Carry the entry's foot-centre + scale to the primed-TNT spawn mixin. The
     *  primed entity's origin is its feet and the render scales up from there,
     *  so Y is the entry's BOTTOM (it sits in its cell), X/Z centred. */
    private static void pushTntContext(BlockPos pos, MicroEntry e) {
        double u = 1.0 / ScaleMath.GRID;
        gulliverblocks.common.TntSpawnContext.push(new Vec3(
                pos.getX() + (e.x + e.size / 2.0) * u,
                pos.getY() + e.y * u,
                pos.getZ() + (e.z + e.size / 2.0) * u), e.scale());
    }

    private static MicroEntry entryFromHit(MicroHostBlockEntity be, BlockPos pos, BlockHitResult hit) {
        Vec3 inward = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i())
                .scale(1.0E-4));
        MicroEntry e = be.entryAt(inward.subtract(pos.getX(), pos.getY(), pos.getZ()));
        if (e == null && !be.entries.isEmpty()) e = be.entries.get(0);
        return e;
    }

    // ------------------------------------------------------------ bonemeal

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return false;
        MicroEntry e = be.bonemealTarget();
        return e != null && e.state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bmb
                && bmb.isValidBonemealTarget(level, pos, e.state);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return false;
        MicroEntry e = be.bonemealTarget();
        return e != null && e.state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bmb
                && bmb.isBonemealSuccess(level, random, pos, e.state);
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return;
        MicroEntry e = be.bonemealTarget();
        if (e != null) be.bonemealEntry(level, e, random);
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
            boolean tnt = e.state.getBlock() instanceof net.minecraft.world.level.block.TntBlock;
            if (tnt) pushTntContext(pos, e); // scale a redstone-triggered ignite
            try {
                EntryWriteGuard.run(level, pos, be.sinkFor(e), () ->
                        e.state.handleNeighborChanged(level, pos, neighborBlock, orientation, movedByPiston));
                be.syncDoublePair(e); // redstone-opened door moves BOTH halves
            } catch (Exception ignored) {
            } finally {
                if (tnt) gulliverblocks.common.TntSpawnContext.clear();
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

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // forward each entry's ambient client particles (torch smoke, furnace
        // glow, redstone dust...), remapped into its scaled sub-cell.
        MicroHostBlockEntity be = host(level, pos);
        if (be == null) return;
        double u = 1.0 / ScaleMath.GRID;
        for (MicroEntry e : List.copyOf(be.entries)) {
            gulliverblocks.common.ParticleRemap.run(pos, e.x * u, e.y * u, e.z * u, e.size * u,
                    () -> e.state.getBlock().animateTick(e.state, level, pos, random));
        }
    }

    @Override
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        MicroHostBlockEntity be = host(level, pos);
        return be != null && be.triggerGuestEvent(id, param);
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
                if (!gulliverblocks.common.DoubleBlocks.isSecondaryHalf(e.state)) {
                    drops.add(ScaledBlockItem.of(e.state.getBlock(), e.step()));
                }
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
