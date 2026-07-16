package gulliverblocks.block;

import gulliverblocks.common.EntryWriteGuard;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.init.GBBlockEntities;
import gulliverblocks.init.GBBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One cell of a 2x/4x/8x scaled block. The min-corner cell is the
 * MASTER: it stores the contained state, renders the scaled model and
 * hosts the guest block entity (a 4x furnace really smelts). All other
 * cells are fillers that know their offset back to the master.
 */
public class BigBlockEntity extends BlockEntity {

    public BlockState contained = Blocks.STONE.defaultBlockState();
    public int step = 1;          // 1..3 -> scale 2/4/8
    public int ox, oy, oz;        // offset from master (0,0,0 = master)
    public CompoundTag guestNbt;
    public BlockEntity guest;

    public BigBlockEntity(BlockPos pos, BlockState state) {
        super(GBBlockEntities.BIG_BLOCK, pos, state);
    }

    /**
     * The whole structure's silhouette: the contained shape scaled up by the
     * cell count, in master-local coordinates (spans [0,n]). Callers translate
     * it into their own cell frame. Computed fresh — getShape only runs for the
     * single highlighted block plus a few raytraces, so this is cheap and never
     * goes stale when the contained state changes.
     */
    public net.minecraft.world.phys.shapes.VoxelShape outlineShapeLocal(
            net.minecraft.world.level.BlockGetter level) {
        net.minecraft.world.phys.shapes.VoxelShape base =
                getContained().getShape(level, masterPos());
        return gulliverblocks.common.ShapeUtil
                .scaleTranslate(base, edgeCells(), 0, 0, 0, false).optimize();
    }

    public boolean isMaster() {
        return ox == 0 && oy == 0 && oz == 0;
    }

    public BlockPos masterPos() {
        return worldPosition.offset(-ox, -oy, -oz);
    }

    public BigBlockEntity master() {
        if (isMaster()) return this;
        return level != null && level.getBlockEntity(masterPos()) instanceof BigBlockEntity be
                ? be : null;
    }

    /** Contained state, resolved through the master. */
    public BlockState getContained() {
        BigBlockEntity m = master();
        return m != null ? m.contained : contained;
    }

    public float scale() {
        return ScaleMath.scaleOf(step);
    }

    public int edgeCells() {
        return ScaleMath.cellSize(step);
    }

    // ------------------------------------------------------------ guest

    public BlockEntity getGuest() {
        if (guest != null) return guest;
        if (level == null || !isMaster() || !(contained.getBlock() instanceof EntityBlock eb)) return null;
        BlockEntity g = eb.newBlockEntity(worldPosition, contained);
        if (g == null) return null;
        g.setLevel(level);
        if (guestNbt != null) {
            try {
                ValueInput in = TagValueInput.create(ProblemReporter.DISCARDING,
                        level.registryAccess(), guestNbt);
                g.loadCustomOnly(in);
            } catch (Exception ignored) {
            }
        }
        guest = g;
        return g;
    }

    public void snapshotGuest() {
        if (guest == null || level == null) return;
        try {
            TagValueOutput out = TagValueOutput.createWithContext(
                    ProblemReporter.DISCARDING, level.registryAccess());
            guest.saveCustomOnly(out);
            guestNbt = out.buildResult();
        } catch (Exception ignored) {
        }
    }

    public EntryWriteGuard.Sink sink() {
        return (newState, flags) -> {
            if (newState.is(GBBlocks.BIG_BLOCK)) return false;
            if (newState.isAir()) {
                // The contained block removed itself (TNT priming, a plant
                // popping). Swallowing this left the whole structure standing —
                // an ignited big TNT stayed put and could be re-lit forever.
                if (level != null && !level.isClientSide()) {
                    BigBlockEntity m = master();
                    if (m != null) BigBlock.teardown(level, m);
                }
                return true;
            }
            if (newState.getBlock() == contained.getBlock()) {
                contained = newState;
                if (guest != null) guest.setBlockState(newState);
                markUpdated();
                return true;
            }
            return true;
        };
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BigBlockEntity be) {
        if (!be.isMaster()) return;
        if (!(be.contained.getBlock() instanceof EntityBlock eb)) return;
        BlockEntity guest = be.getGuest();
        if (guest == null) return;
        BlockEntityTicker<BlockEntity> ticker = tickerFor(eb, level, be, guest);
        if (ticker == null) return;
        EntryWriteGuard.run(level, pos, be.sink(),
                () -> ticker.tick(level, pos, be.contained, guest));
    }

    // ------------------------------------------------------------ scaled growth

    /**
     * Forward the master's random tick to the contained block. Growers
     * (saplings/cane/cactus/stems) capture their placements and rebuild them as
     * scaled structures; everything else advances in place through the sink
     * (a giant crop ripening, a giant lamp toggling).
     */
    public void forwardRandomTick(net.minecraft.server.level.ServerLevel server,
                                  net.minecraft.util.RandomSource random) {
        if (!isMaster() || !contained.isRandomlyTicking()) return;
        grow(server, random, () -> contained.randomTick(server, worldPosition, random));
    }

    /** Bonemeal the contained crop/sapling (growers rebuild at scale, crops
     *  advance in place) — same split as {@link #forwardRandomTick}. */
    public void bonemeal(net.minecraft.server.level.ServerLevel server,
                         net.minecraft.util.RandomSource random) {
        if (!isMaster()) return;
        grow(server, random, () -> ((net.minecraft.world.level.block.BonemealableBlock)
                contained.getBlock()).performBonemeal(server, random, worldPosition, contained));
    }

    private void grow(net.minecraft.server.level.ServerLevel server,
                      net.minecraft.util.RandomSource random, Runnable action) {
        if (gulliverblocks.common.GrowthCapture.isGrower(contained)) {
            growContained(server, random, action);
        } else {
            EntryWriteGuard.run(server, worldPosition, sink(), action);
        }
    }

    private void growContained(net.minecraft.server.level.ServerLevel server,
                               net.minecraft.util.RandomSource random, Runnable action) {
        final int n = edgeCells();
        final BlockPos pm = worldPosition;
        EntryWriteGuard.CaptureEnv env = (rx, ry, rz) ->
                bigScaledLookup(server, pm.offset(rx * n, ry * n, rz * n));
        java.util.Map<BlockPos, BlockState> writes = EntryWriteGuard.runCapturing(
                server, pm, env, action);
        if (writes.isEmpty()) return;

        long cells = 0;
        for (BlockState s : writes.values()) {
            if (!s.isAir()) cells += (long) n * n * n;
        }
        if (cells == 0) return;
        if (cells > gulliverblocks.common.GrowthCapture.MAX_BIG_GROWTH_CELLS) {
            gulliverblocks.GulliverBlocks.LOGGER.info(
                    "Scaled growth skipped: {} cells exceeds budget {} (block was left as-is)",
                    cells, gulliverblocks.common.GrowthCapture.MAX_BIG_GROWTH_CELLS);
            return;
        }
        // clear the source structure, then rebuild each captured block as a
        // scaled structure at n cells per vanilla block.
        BigBlock.teardown(server, this);
        for (java.util.Map.Entry<BlockPos, BlockState> w : writes.entrySet()) {
            BlockState s = w.getValue();
            if (s.isAir()) continue;
            BlockPos rel = w.getKey();
            BlockPos min = pm.offset(rel.getX() * n, rel.getY() * n, rel.getZ() * n);
            if (BigBlock.canPlaceStructure(server, min, step)) {
                BigBlock.placeStructure(server, min, s, step, null);
            }
        }
    }

    /** The contained state of a scaled structure whose master sits at {@code pos},
     *  or null — lets a growing plant see its own already-placed scaled segments. */
    private static BlockState bigScaledLookup(net.minecraft.server.level.ServerLevel server, BlockPos pos) {
        BigBlockEntity be = BigBlock.cell(server, pos);
        if (be == null) return null;
        BigBlockEntity m = be.master();
        return m != null && m.getBlockPos().equals(pos) ? m.contained : null;
    }

    /** Client-side: tick the master guest's own client ticker so its block-entity
     *  animation runs (e.g. a scaled chest's lid). */
    public static void clientTick(Level level, BlockPos pos, BlockState state, BigBlockEntity be) {
        if (!be.isMaster() || !(be.contained.getBlock() instanceof EntityBlock eb)) return;
        BlockEntity guest = be.getGuest();
        if (guest == null) return;
        BlockEntityTicker<BlockEntity> ticker = tickerFor(eb, level, be, guest);
        if (ticker != null) {
            try {
                ticker.tick(level, pos, be.contained, guest);
            } catch (Exception ignored) {
            }
        }
    }

    /** Forward a block event (chest lid open, etc.) to the master's guest entity. */
    public boolean triggerGuestEvent(int id, int param) {
        BlockEntity g = getGuest();
        return g != null && g.triggerEvent(id, param);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockEntityTicker<BlockEntity> tickerFor(EntityBlock eb, Level level,
                                                            BigBlockEntity be, BlockEntity guest) {
        try {
            return (BlockEntityTicker<BlockEntity>) eb.getTicker(level, be.contained,
                    (BlockEntityType) guest.getType());
        } catch (Exception ex) {
            return null;
        }
    }

    // ------------------------------------------------------------ removal

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide()) {
            BigBlock.onCellDestroyed(level, pos, this);
        }
    }

    // ------------------------------------------------------------ sync

    public void markUpdated() {
        setChanged();
        if (level == null) return;
        // Keep every cell's LIGHT in sync with the contained block's current
        // emission (a giant furnace that lights up, a redstone lamp toggling).
        // Only the master knows `contained`; a same-block LIGHT change keeps
        // each cell's BE (LevelChunk removes a BE only when the block itself
        // changes), so this does not disturb the structure.
        if (isMaster()) {
            int light = contained.getLightEmission();
            BlockState cur = getBlockState();
            if (cur.hasProperty(BigBlock.LIGHT) && cur.getValue(BigBlock.LIGHT) != light) {
                int n = edgeCells();
                BlockState lit = cur.setValue(BigBlock.LIGHT, light);
                for (int x = 0; x < n; x++)
                    for (int y = 0; y < n; y++)
                        for (int z = 0; z < n; z++) {
                            BlockPos p = worldPosition.offset(x, y, z);
                            if (level.getBlockState(p).is(GBBlocks.BIG_BLOCK)) {
                                level.setBlock(p, lit, 3);
                            }
                        }
                return; // the setBlock above already re-sent updates
            }
        }
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        snapshotGuest();
        out.store("contained", BlockState.CODEC, contained);
        out.putInt("step", step);
        out.putInt("ox", ox);
        out.putInt("oy", oy);
        out.putInt("oz", oz);
        if (guestNbt != null && !guestNbt.isEmpty()) {
            out.store("guest", CompoundTag.CODEC, guestNbt);
        }
    }

    @Override
    public void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        contained = in.read("contained", BlockState.CODEC).orElse(Blocks.STONE.defaultBlockState());
        step = Math.max(1, Math.min(3, in.getIntOr("step", 1)));
        ox = in.getIntOr("ox", 0);
        oy = in.getIntOr("oy", 0);
        oz = in.getIntOr("oz", 0);
        in.read("guest", CompoundTag.CODEC).ifPresent(tag -> guestNbt = tag);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
