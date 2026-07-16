package gulliverblocks.block;

import com.mojang.serialization.MapCodec;
import gulliverblocks.common.EntryWriteGuard;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.common.ShapeUtil;
import gulliverblocks.item.ScaledBlockItem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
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
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A 2x/4x/8x scaled block occupying scale^3 world cells. Each cell
 * derives its outline/collision from the master's contained state
 * scaled up and clipped to that cell, so a giant slab or giant stairs
 * collide exactly like they look. Breaking any cell fells the whole
 * structure (once), harder proportionally to its size.
 */
public class BigBlock extends Block
        implements EntityBlock, net.minecraft.world.level.block.BonemealableBlock {

    public static final net.minecraft.world.level.block.state.properties.IntegerProperty LIGHT =
            MicroHostBlock.LIGHT;
    public static final MapCodec<BigBlock> CODEC = simpleCodec(BigBlock::new);

    /** Re-entrancy guard for structure teardown. */
    private static final ThreadLocal<Set<BlockPos>> TEARING = ThreadLocal.withInitial(HashSet::new);

    public BigBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIGHT, 0));
    }

    @Override
    public MapCodec<? extends BigBlock> codec() {
        return CODEC;
    }

    @Override
    public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT);
    }

    public static BigBlockEntity cell(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BigBlockEntity be ? be : null;
    }

    // ------------------------------------------------------------ placement

    /**
     * Place a whole scaled structure with its master (min corner) at minPos.
     * Assumes the region was already checked with canPlaceStructure.
     */
    public static void placeStructure(Level level, BlockPos minPos, BlockState contained,
                                      int step, CompoundTag guestNbt) {
        int n = ScaleMath.cellSize(step);
        int light = contained.getLightEmission();
        BlockState cellState = gulliverblocks.init.GBBlocks.BIG_BLOCK.defaultBlockState()
                .setValue(LIGHT, light);
        for (int x = 0; x < n; x++)
            for (int y = 0; y < n; y++)
                for (int z = 0; z < n; z++) {
                    BlockPos p = minPos.offset(x, y, z);
                    level.setBlock(p, cellState, 3);
                    if (level.getBlockEntity(p) instanceof BigBlockEntity be) {
                        be.contained = contained;
                        be.step = step;
                        be.ox = x;
                        be.oy = y;
                        be.oz = z;
                        if (x == 0 && y == 0 && z == 0) be.guestNbt = guestNbt;
                        be.markUpdated();
                    }
                }
    }

    public static boolean canPlaceStructure(Level level, BlockPos minPos, int step) {
        int n = ScaleMath.cellSize(step);
        for (int x = 0; x < n; x++)
            for (int y = 0; y < n; y++)
                for (int z = 0; z < n; z++) {
                    BlockPos p = minPos.offset(x, y, z);
                    if (level.isOutsideBuildHeight(p)) return false;
                    BlockState s = level.getBlockState(p);
                    if (!s.isAir() && !s.canBeReplaced()) return false;
                }
        return true;
    }

    /** Remove every cell of the structure this cell belongs to. No drops. */
    public static void teardown(Level level, BigBlockEntity anyCell) {
        BlockPos master = anyCell.masterPos();
        Set<BlockPos> tearing = TEARING.get();
        if (!tearing.add(master)) return;
        try {
            int n = anyCell.edgeCells();
            for (int x = 0; x < n; x++)
                for (int y = 0; y < n; y++)
                    for (int z = 0; z < n; z++) {
                        BlockPos p = master.offset(x, y, z);
                        if (level.getBlockState(p).is(gulliverblocks.init.GBBlocks.BIG_BLOCK)) {
                            level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
        } finally {
            tearing.remove(master);
        }
    }

    private static boolean isTearing(BlockPos masterPos) {
        return TEARING.get().contains(masterPos);
    }

    // ------------------------------------------------------------ block entity

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BigBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (type != gulliverblocks.init.GBBlockEntities.BIG_BLOCK) return null;
        return level.isClientSide()
                ? (lvl, pos, st, be) -> BigBlockEntity.clientTick(lvl, pos, st, (BigBlockEntity) be)
                : (lvl, pos, st, be) -> BigBlockEntity.serverTick(lvl, pos, st, (BigBlockEntity) be);
    }

    @Override
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BigBlockEntity m = master(level, pos);
        return m != null && m.triggerGuestEvent(id, param);
    }

    // ------------------------------------------------------------ shapes

    /**
     * COLLISION stays per-cell: the collision broadphase only queries block
     * positions the entity's AABB actually overlaps, so each cell must own the
     * slice of the giant shape that falls inside it (else entities drop through
     * every non-master cell). Clipped to the unit cell.
     */
    private VoxelShape collisionFor(BlockGetter level, BlockPos pos, CollisionContext ctx) {
        BigBlockEntity be = cell(level, pos);
        if (be == null) return Shapes.block();
        // thread the query context so context-sensitive contained blocks (and a
        // shrunk player's collision mixins) see the real querying entity.
        VoxelShape base = be.getContained().getCollisionShape(level, be.masterPos(), ctx);
        if (base == Shapes.block() || base.isEmpty()) {
            return base; // fast path: full cube (or none) fills this cell exactly
        }
        return ShapeUtil.scaleTranslate(base, be.edgeCells(), -be.ox, -be.oy, -be.oz, true);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // OUTLINE + crosshair raytrace read this. Return the WHOLE structure's
        // silhouette (in this cell's local frame, NOT clipped to the cell) so a
        // 2x/4x/8x block reads as one hitbox — pointing at any cell highlights the
        // full shape. A solid cube collapses to a single n^3 AABB.
        BigBlockEntity be = cell(level, pos);
        if (be == null) return Shapes.block();
        VoxelShape whole = be.outlineShapeLocal(level).move(-be.ox, -be.oy, -be.oz);
        return whole.isEmpty() ? Shapes.block() : whole;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                        CollisionContext context) {
        return collisionFor(level, pos, context);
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
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    // ------------------------------------------------------------ mining

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BigBlockEntity be = cell(level, pos);
        if (be == null) return 1.0F;
        BigBlockEntity master = be.master();
        float scale = master != null ? master.scale() : be.scale();
        float base = be.getContained().getDestroyProgress(player, level, pos);
        return base * ScaleMath.destroyProgressFactor(scale);
    }

    // ------------------------------------------------------------ interaction

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        BigBlockEntity be = cell(level, pos);
        BigBlockEntity master = be != null ? be.master() : null;
        if (master == null) return InteractionResult.PASS;
        BlockPos masterPos = master.getBlockPos();

        // container/menu guests FIRST (see MicroHostBlock.useWithoutItem):
        // chest/furnace/barrel return SUCCESS even when their BE lookup finds
        // our cell instead of themselves, so forwarding first is a dead end.
        if (master.getGuest() instanceof MenuProvider) {
            if (!level.isClientSide()) {
                player.openMenu((MenuProvider) master.getGuest());
            }
            return InteractionResult.SUCCESS;
        }

        InteractionResult[] result = {InteractionResult.PASS};
        EntryWriteGuard.run(level, masterPos, master.sink(), () ->
                result[0] = master.contained.useWithoutItem(level, player, hit.withPosition(masterPos)));
        return result[0];
    }

    @Override
    public InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                       Player player, InteractionHand hand, BlockHitResult hit) {
        BigBlockEntity be = cell(level, pos);
        BigBlockEntity master = be != null ? be.master() : null;
        if (master == null) return InteractionResult.PASS;
        if (stack.getItem() instanceof gulliverblocks.item.ResizingWandItem
                || stack.getItem() instanceof ScaledBlockItem) {
            return InteractionResult.PASS;
        }
        BlockPos masterPos = master.getBlockPos();
        boolean tnt = master.contained.getBlock() instanceof net.minecraft.world.level.block.TntBlock;
        if (tnt) pushTntContext(master);
        InteractionResult[] result = {InteractionResult.PASS};
        try {
            EntryWriteGuard.run(level, masterPos, master.sink(), () ->
                    result[0] = master.contained.useItemOn(stack, level, player, hand,
                            hit.withPosition(masterPos)));
        } finally {
            if (tnt) gulliverblocks.common.TntSpawnContext.clear();
        }
        return result[0];
    }

    // ------------------------------------------------------------ TNT detonation

    /** A nearby explosion re-primes a contained TNT at its own scale (chain
     *  detonation). Only the master spawns it; the rest is torn down as usual. */
    @Override
    public void onExplosionHit(BlockState state, net.minecraft.server.level.ServerLevel level,
                               BlockPos pos, net.minecraft.world.level.Explosion explosion,
                               java.util.function.BiConsumer<ItemStack, BlockPos> drops) {
        BigBlockEntity be = cell(level, pos);
        if (be != null && be.isMaster()
                && be.contained.getBlock() instanceof net.minecraft.world.level.block.TntBlock) {
            gulliverblocks.common.TntSpawnContext.spawnScaledTnt(level, structureFoot(be),
                    be.scale(), gulliverblocks.common.TntSpawnContext.chainFuse(level.getRandom()),
                    explosion.getIndirectSourceEntity());
        }
        super.onExplosionHit(state, level, pos, explosion, drops);
    }

    /** A flaming arrow lights a scaled TNT, at its scale. */
    @Override
    public void onProjectileHit(Level level, BlockState state, BlockHitResult hit,
                                net.minecraft.world.entity.projectile.Projectile projectile) {
        if (level instanceof net.minecraft.server.level.ServerLevel server && projectile.isOnFire()) {
            BigBlockEntity be = cell(level, hit.getBlockPos());
            BigBlockEntity m = be != null ? be.master() : null;
            if (m != null && m.contained.getBlock() instanceof net.minecraft.world.level.block.TntBlock) {
                gulliverblocks.common.TntSpawnContext.spawnScaledTnt(server, structureFoot(m),
                        m.scale(), 80,
                        net.minecraft.world.level.Explosion.getIndirectSourceEntity(projectile));
                teardown(level, m);
            }
        }
        super.onProjectileHit(level, state, hit, projectile);
    }

    private static net.minecraft.world.phys.Vec3 structureFoot(BigBlockEntity master) {
        int n = master.edgeCells();
        BlockPos pm = master.getBlockPos();
        return new net.minecraft.world.phys.Vec3(pm.getX() + n / 2.0, pm.getY(), pm.getZ() + n / 2.0);
    }

    /** Carry the structure's foot-centre + scale to the primed-TNT spawn mixin
     *  (feet at the structure bottom so the scaled render sits on the ground). */
    private static void pushTntContext(BigBlockEntity master) {
        int n = master.edgeCells();
        BlockPos pm = master.getBlockPos();
        gulliverblocks.common.TntSpawnContext.push(new net.minecraft.world.phys.Vec3(
                pm.getX() + n / 2.0, pm.getY(), pm.getZ() + n / 2.0), master.scale());
    }

    // ------------------------------------------------------------ redstone

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        BigBlockEntity be = cell(level, pos);
        return be == null ? 0 : be.getContained().getSignal(level, pos, dir);
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        BigBlockEntity be = cell(level, pos);
        return be == null ? 0 : be.getContained().getDirectSignal(level, pos, dir);
    }

    // ------------------------------------------------------------ bonemeal

    private static BigBlockEntity master(BlockGetter level, BlockPos pos) {
        BigBlockEntity be = cell(level, pos);
        return be != null ? be.master() : null;
    }

    @Override
    public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level, BlockPos pos,
                                         BlockState state) {
        BigBlockEntity m = master(level, pos);
        return m != null && m.getContained().getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bmb
                && bmb.isValidBonemealTarget(level, m.getBlockPos(), m.getContained());
    }

    @Override
    public boolean isBonemealSuccess(Level level, net.minecraft.util.RandomSource random, BlockPos pos,
                                     BlockState state) {
        BigBlockEntity m = master(level, pos);
        return m != null && m.getContained().getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bmb
                && bmb.isBonemealSuccess(level, random, m.getBlockPos(), m.getContained());
    }

    @Override
    public void performBonemeal(net.minecraft.server.level.ServerLevel level,
                                net.minecraft.util.RandomSource random, BlockPos pos, BlockState state) {
        BigBlockEntity m = master(level, pos);
        if (m != null) m.bonemeal(level, random);
    }

    // ------------------------------------------------------------ ticks

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true; // the master forwards to the contained block; fillers no-op
    }

    @Override
    public void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level,
                           BlockPos pos, net.minecraft.util.RandomSource random) {
        BigBlockEntity be = cell(level, pos);
        if (be != null && be.isMaster()) {
            be.forwardRandomTick(level, random);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos,
                            net.minecraft.util.RandomSource random) {
        // master forwards the contained block's ambient particles, spread over
        // the whole structure (each cell is a candidate; master-only avoids n^3).
        BigBlockEntity be = cell(level, pos);
        if (be == null || !be.isMaster()) return;
        gulliverblocks.common.ParticleRemap.run(pos, 0, 0, 0, be.edgeCells(),
                () -> be.contained.getBlock().animateTick(be.contained, level, pos, random));
    }

    // ------------------------------------------------------------ drops & removal

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>();
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof BigBlockEntity big && big.isMaster()
                && !gulliverblocks.common.DoubleBlocks.isSecondaryHalf(big.contained)) {
            drops.add(ScaledBlockItem.of(big.contained.getBlock(), big.step));
        }
        return drops;
    }

    /**
     * Called from BigBlockEntity.preRemoveSideEffects when a cell is
     * destroyed externally (explosion, /setblock, another mod): the rest
     * of the structure follows, and the master yields the item + contents.
     */
    public static void onCellDestroyed(Level level, BlockPos pos, BigBlockEntity be) {
        BlockPos masterPos = be.masterPos();
        if (isTearing(masterPos)) return;
        if (be.isMaster()) {
            BlockEntity guest = be.getGuest();
            if (guest instanceof Container container) {
                Containers.dropContents(level, pos, container);
            }
        } else if (level.getBlockEntity(masterPos) instanceof BigBlockEntity master
                && master.isMaster()) {
            // make the master drop its item + contents, then teardown handles the rest
            BlockEntity guest = master.getGuest();
            if (guest instanceof Container container) {
                Containers.dropContents(level, masterPos, container);
            }
            Set<BlockPos> tearing = TEARING.get();
            tearing.add(masterPos);
            try {
                level.destroyBlock(masterPos, true);
            } finally {
                tearing.remove(masterPos);
            }
        }
        teardown(level, be);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state,
                                          boolean includeData) {
        BigBlockEntity be = cell(level, pos);
        if (be != null) {
            BigBlockEntity master = be.master();
            int step = master != null ? master.step : be.step;
            return ScaledBlockItem.of(be.getContained().getBlock(), step);
        }
        return ItemStack.EMPTY;
    }
}
