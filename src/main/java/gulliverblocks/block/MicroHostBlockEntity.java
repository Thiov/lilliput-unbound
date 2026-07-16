package gulliverblocks.block;

import gulliverblocks.common.EntryWriteGuard;
import gulliverblocks.common.MicroEntry;
import gulliverblocks.common.ScaleMath;
import gulliverblocks.init.GBBlockEntities;
import gulliverblocks.init.GBBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Holds any number of sub-1-scale blocks (from any mod) on an 8x8x8
 * micro grid, plus finite water/lava voxels on the same grid. Contained
 * blocks keep their behavior: block entities are hosted as live
 * "guests" (a 1/8 furnace smelts), scheduled/random ticks are
 * forwarded, and state writes are redirected back into the entry by
 * EntryWriteGuard.
 */
public class MicroHostBlockEntity extends BlockEntity {

    public final List<MicroEntry> entries = new ArrayList<>();
    /**
     * Per-voxel fluid, one byte per micro cell (index = (y&lt;&lt;6)|(z&lt;&lt;3)|x).
     * Encoded like a scaled-down vanilla fluid: bits 0-3 = amount 1..8 (0 =
     * empty), 0x10 = source, 0x20 = falling. Water/lava behave like the real
     * liquids (sources feed decreasing-level flow, water pours straight down),
     * just 1:1 smaller.
     */
    public final byte[] water = new byte[512];
    public final byte[] lava = new byte[512];

    public static final int FL_AMOUNT = 0x0F;
    public static final int FL_SOURCE = 0x10;
    public static final int FL_FALLING = 0x20;

    public int fluidClock;

    /** Composed shapes, cached because Properties.dynamicShape() disables the
     *  vanilla per-state cache and these are queried every frame / collision step. */
    private VoxelShape cachedOutline;
    private VoxelShape cachedCollision;
    private VoxelShape cachedFluid;

    public MicroHostBlockEntity(BlockPos pos, BlockState state) {
        super(GBBlockEntities.MICRO_HOST, pos, state);
    }

    // ------------------------------------------------------------ shapes

    public void invalidateShapes() {
        cachedOutline = null;
        cachedCollision = null;
        cachedFluid = null;
    }

    /** Targetable outline: entry shapes plus fluid voxels (so a fluid-only
     *  host can still be crosshaired, broken and resized). */
    public VoxelShape outlineShape() {
        if (cachedOutline == null) {
            cachedOutline = buildOutline();
        }
        return cachedOutline;
    }

    /** Solid collision from entries only (fluids never collide), empty context. */
    public VoxelShape collisionShape() {
        if (cachedCollision == null) {
            cachedCollision = buildCollision(net.minecraft.world.phys.shapes.CollisionContext.empty());
        }
        return cachedCollision;
    }

    /**
     * Collision for a specific query context. The cached shape is only valid for
     * the empty (context-free) case (pathfinding, light, etc.); an entity query
     * carries a real CollisionContext that context-sensitive guests need, so it
     * is built fresh and never cached.
     */
    public VoxelShape collisionShape(net.minecraft.world.phys.shapes.CollisionContext ctx) {
        if (ctx == net.minecraft.world.phys.shapes.CollisionContext.empty()) {
            return collisionShape();
        }
        return buildCollision(ctx);
    }

    /**
     * Targetable outline from ENTRIES only. Fluid is deliberately excluded so a
     * micro puddle behaves like real water — the crosshair passes through it and
     * it can't be mined. (The wand removes it via its own fluid raycast.)
     */
    private VoxelShape buildOutline() {
        VoxelShape shape = Shapes.empty();
        for (MicroEntry e : entries) {
            shape = Shapes.joinUnoptimized(shape, e.shape(level, worldPosition), BooleanOp.OR);
        }
        shape = shape.optimize();
        // safety valve: an entry whose state has no shape would otherwise leave
        // the host untargetable and stuck. A fluid-only host stays truly empty.
        return !entries.isEmpty() && shape.isEmpty() ? Shapes.box(0, 0, 0, 1, 0.01, 1) : shape;
    }

    /** Fluid voxels merged into X-runs — used by the wand's fluid raycast (the
     *  outline no longer contains them). Cached like the other shapes. */
    public VoxelShape fluidShape() {
        if (cachedFluid == null) {
            VoxelShape shape = Shapes.empty();
            double u = 1.0 / ScaleMath.GRID;
            for (int y = 0; y < ScaleMath.GRID; y++)
                for (int z = 0; z < ScaleMath.GRID; z++) {
                    int x = 0;
                    while (x < ScaleMath.GRID) {
                        if (!bit(water, idx(x, y, z)) && !bit(lava, idx(x, y, z))) { x++; continue; }
                        int start = x;
                        while (x < ScaleMath.GRID
                                && (bit(water, idx(x, y, z)) || bit(lava, idx(x, y, z)))) x++;
                        shape = Shapes.joinUnoptimized(shape,
                                Shapes.box(start * u, y * u, z * u, x * u, (y + 1) * u, (z + 1) * u),
                                BooleanOp.OR);
                    }
                }
            cachedFluid = shape.optimize();
        }
        return cachedFluid;
    }

    private VoxelShape buildCollision(net.minecraft.world.phys.shapes.CollisionContext ctx) {
        VoxelShape shape = Shapes.empty();
        for (MicroEntry e : entries) {
            shape = Shapes.joinUnoptimized(shape, e.collisionShape(level, worldPosition, ctx), BooleanOp.OR);
        }
        return shape.optimize();
    }

    // ------------------------------------------------------------ bits

    public static int idx(int x, int y, int z) {
        return (y << 6) | (z << 3) | x;
    }

    // --- entry-occupancy bitset (long[8], 1 bit per voxel) ---
    public static boolean bit(long[] bits, int i) {
        return (bits[i >> 6] & (1L << (i & 63))) != 0;
    }

    public static void setBit(long[] bits, int i, boolean value) {
        if (value) bits[i >> 6] |= (1L << (i & 63));
        else bits[i >> 6] &= ~(1L << (i & 63));
    }

    // --- fluid voxels (byte[512], amount + flags) ---
    /** Fluid amount 1..8 in this voxel, 0 if empty. */
    public static int amt(byte[] fluid, int i) {
        return fluid[i] & FL_AMOUNT;
    }

    public static boolean isSource(byte[] fluid, int i) {
        return (fluid[i] & FL_SOURCE) != 0;
    }

    public static boolean isFalling(byte[] fluid, int i) {
        return (fluid[i] & FL_FALLING) != 0;
    }

    public static void set(byte[] fluid, int i, int amount, boolean source, boolean falling) {
        fluid[i] = (byte) ((amount & FL_AMOUNT) | (source ? FL_SOURCE : 0) | (falling ? FL_FALLING : 0));
    }

    /** Presence overload so placement/clear call sites read naturally; placing
     *  sets a full source, clearing empties the voxel. */
    public static boolean bit(byte[] fluid, int i) {
        return fluid[i] != 0;
    }

    public static void setBit(byte[] fluid, int i, boolean value) {
        fluid[i] = value ? (byte) (8 | FL_SOURCE) : 0;
    }

    public boolean hasFluid() {
        for (int i = 0; i < 512; i++) if (water[i] != 0 || lava[i] != 0) return true;
        return false;
    }

    public int fluidCount(byte[] fluid) {
        int n = 0;
        for (int i = 0; i < 512; i++) if (fluid[i] != 0) n++;
        return n;
    }

    public boolean isEmpty() {
        return entries.isEmpty() && !hasFluid();
    }

    /** Solid occupancy of all entries, for the fluid sim and placement checks. */
    public long[] solidBits() {
        long[] solid = new long[8];
        for (MicroEntry e : entries) {
            for (int dy = 0; dy < e.size; dy++)
                for (int dz = 0; dz < e.size; dz++)
                    for (int dx = 0; dx < e.size; dx++)
                        setBit(solid, idx(e.x + dx, e.y + dy, e.z + dz), true);
        }
        return solid;
    }

    // ------------------------------------------------------------ entries

    public MicroEntry entryAt(Vec3 local) {
        for (MicroEntry e : entries) {
            if (e.contains(local)) return e;
        }
        return null;
    }

    /** Nearest entry hit by a world-space ray, for targeting. */
    public MicroEntry entryAlongRay(Vec3 from, Vec3 to) {
        MicroEntry best = null;
        double bestDist = Double.MAX_VALUE;
        for (MicroEntry e : entries) {
            AABB box = e.localBounds().move(worldPosition);
            var clip = box.clip(from, to);
            if (clip.isPresent()) {
                double d = clip.get().distanceToSqr(from);
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                }
            }
        }
        return best;
    }

    public boolean canPlace(int x, int y, int z, int size) {
        if (x < 0 || y < 0 || z < 0 || x + size > ScaleMath.GRID
                || y + size > ScaleMath.GRID || z + size > ScaleMath.GRID) return false;
        for (MicroEntry e : entries) {
            if (e.overlaps(x, y, z, size)) return false;
        }
        return true;
    }

    public MicroEntry addEntry(int x, int y, int z, int size, BlockState state, CompoundTag guestNbt) {
        MicroEntry e = new MicroEntry(x, y, z, size, state);
        e.guestNbt = guestNbt;
        // placing displaces fluid voxels
        for (int dy = 0; dy < size; dy++)
            for (int dz = 0; dz < size; dz++)
                for (int dx = 0; dx < size; dx++) {
                    int i = idx(x + dx, y + dy, z + dz);
                    setBit(water, i, false);
                    setBit(lava, i, false);
                }
        entries.add(e);
        markUpdated();
        return e;
    }

    public void removeEntry(MicroEntry e, boolean dropGuestContents) {
        if (dropGuestContents && level != null && !level.isClientSide()) {
            dropGuestContentsOf(e);
        }
        if (e.guest != null) e.guest.setRemoved();
        entries.remove(e);
        markUpdated();
    }

    public void dropGuestContentsOf(MicroEntry e) {
        BlockEntity g = e.guest;
        if (g == null && e.guestNbt != null) g = guestFor(e);
        if (g instanceof Container container) {
            Containers.dropContents(level, worldPosition, container);
        }
    }

    public boolean containsBlock(Block block) {
        for (MicroEntry e : entries) {
            if (e.state.is(block)) return true;
        }
        return false;
    }

    public boolean ownsGuest(BlockEntity be) {
        for (MicroEntry e : entries) {
            if (e.guest == be) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ guests

    /** Lazily create the live guest block entity for an entry, if its block has one. */
    public BlockEntity guestFor(MicroEntry e) {
        if (e.guest != null) return e.guest;
        if (level == null || !(e.state.getBlock() instanceof EntityBlock eb)) return null;
        BlockEntity guest = eb.newBlockEntity(worldPosition, e.state);
        if (guest == null) return null;
        guest.setLevel(level);
        if (e.guestNbt != null) {
            try {
                ValueInput in = TagValueInput.create(ProblemReporter.DISCARDING,
                        level.registryAccess(), e.guestNbt);
                guest.loadCustomOnly(in);
            } catch (Exception ignored) {
            }
        }
        e.guest = guest;
        return guest;
    }

    /** Persist all live guests back into their entries' NBT. */
    public void snapshotGuests() {
        if (level == null) return;
        for (MicroEntry e : entries) {
            if (e.guest != null) {
                try {
                    TagValueOutput out = TagValueOutput.createWithContext(
                            ProblemReporter.DISCARDING, level.registryAccess());
                    e.guest.saveCustomOnly(out);
                    e.guestNbt = out.buildResult();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Redirect sink for forwarded callbacks of one entry. */
    public EntryWriteGuard.Sink sinkFor(MicroEntry e) {
        return (newState, flags) -> {
            if (newState.is(GBBlocks.MICRO_HOST)) return false; // our own writes pass through
            if (newState.isAir()) {
                removeEntry(e, true);
                return true;
            }
            if (newState.getBlock() == e.state.getBlock()) {
                e.state = newState;
                if (e.guest != null) e.guest.setBlockState(newState);
                markUpdated();
                return true;
            }
            return true; // swallow foreign writes rather than losing the host
        };
    }

    // ------------------------------------------------------------ ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, MicroHostBlockEntity be) {
        // tick guest block entities (furnaces smelt, hoppers... at 1/8 scale)
        if (!be.entries.isEmpty()) {
            for (MicroEntry e : List.copyOf(be.entries)) {
                if (!(e.state.getBlock() instanceof EntityBlock eb)) continue;
                BlockEntity guest = be.guestFor(e);
                if (guest == null) continue;
                BlockEntityTicker<BlockEntity> ticker = getTickerFor(eb, level, e, guest);
                if (ticker == null) continue;
                EntryWriteGuard.run(level, pos, be.sinkFor(e),
                        () -> ticker.tick(level, pos, e.state, guest));
            }
        }
        // scaled vanilla fluid: water updates every 5 ticks, lava every 30
        if (be.hasFluid()) {
            be.fluidClock++;
            gulliverblocks.common.MicroFluidSim.tick(be, be.fluidClock);
        } else {
            be.fluidClock = 0;
        }
        // dissolve empty hosts
        if (be.isEmpty()) {
            level.removeBlock(pos, false);
        }
    }

    /** Client-side: tick each guest's own client ticker so block-entity
     *  animations run (e.g. a scaled chest's lid). */
    public static void clientTick(Level level, BlockPos pos, BlockState state, MicroHostBlockEntity be) {
        for (MicroEntry e : List.copyOf(be.entries)) {
            if (!(e.state.getBlock() instanceof EntityBlock eb)) continue;
            BlockEntity guest = be.guestFor(e);
            if (guest == null) continue;
            BlockEntityTicker<BlockEntity> ticker = getTickerFor(eb, level, e, guest);
            if (ticker != null) {
                try {
                    ticker.tick(level, pos, e.state, guest);
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * After a scaled door/bed half changes (opened, powered, occupied), copy its
     * shared properties onto the paired half so BOTH move together instead of
     * only the half the player pointed at.
     */
    public void syncDoublePair(MicroEntry e) {
        net.minecraft.core.Direction d = gulliverblocks.common.DoubleBlocks.pairDirection(e.state);
        if (d == null) return;
        int px = e.x + d.getStepX() * e.size;
        int py = e.y + d.getStepY() * e.size;
        int pz = e.z + d.getStepZ() * e.size;
        for (MicroEntry o : entries) {
            if (o == e || o.size != e.size || o.x != px || o.y != py || o.z != pz) continue;
            if (o.state.getBlock() != e.state.getBlock()) continue;
            BlockState synced = gulliverblocks.common.DoubleBlocks.syncHalf(e.state, o.state);
            if (synced != o.state) {
                o.state = synced;
                markUpdated();
            }
            return;
        }
    }

    /** Forward a block event (e.g. chest lid open, id 1) to the guest entities so
     *  their animation triggers. See MixinServerLevelBlockEvent for delivery. */
    public boolean triggerGuestEvent(int id, int param) {
        boolean handled = false;
        for (MicroEntry e : entries) {
            BlockEntity g = guestFor(e);
            if (g != null && g.triggerEvent(id, param)) handled = true;
        }
        return handled;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockEntityTicker<BlockEntity> getTickerFor(EntityBlock eb, Level level,
                                                               MicroEntry e, BlockEntity guest) {
        try {
            return (BlockEntityTicker<BlockEntity>) eb.getTicker(level, e.state,
                    (BlockEntityType) guest.getType());
        } catch (Exception ex) {
            return null;
        }
    }

    public void forwardScheduledTick(Block block) {
        if (!(level instanceof ServerLevel server)) return;
        for (MicroEntry e : List.copyOf(entries)) {
            if (e.state.is(block)) {
                EntryWriteGuard.run(level, worldPosition, sinkFor(e),
                        () -> e.state.tick(server, worldPosition, server.getRandom()));
            }
        }
    }

    public void forwardRandomTick(ServerLevel server, RandomSource random) {
        for (MicroEntry e : List.copyOf(entries)) {
            if (!e.state.isRandomlyTicking()) continue;
            if (gulliverblocks.common.GrowthCapture.isGrower(e.state)) {
                // saplings/cane/cactus/stems grow by placing blocks elsewhere:
                // capture that structure and rebuild it at this entry's scale.
                growEntry(server, e, random);
            } else {
                EntryWriteGuard.run(server, worldPosition, sinkFor(e),
                        () -> e.state.randomTick(server, worldPosition, random));
            }
        }
    }

    // ------------------------------------------------------------ scaled growth

    /**
     * Run a grower entry's random tick with writes captured and the world
     * presented as a scaled-down view of itself, then rebuild whatever it grew
     * (a tree, a taller stalk, a fruit) as micro entries at the same 1/8-grid
     * scale — spilling into neighbouring host cells (created as needed) when the
     * structure is taller/wider than the eight micro units of one cell.
     */
    private void growEntry(ServerLevel server, MicroEntry e, RandomSource random) {
        captureGrow(server, e, () -> e.state.randomTick(server, worldPosition, random));
    }

    /** The entry a bonemeal click should affect (stashed at click time, else the
     *  first bonemealable entry for the dispenser path). */
    public transient MicroEntry pendingBonemeal;

    public MicroEntry bonemealTarget() {
        if (pendingBonemeal != null && entries.contains(pendingBonemeal)
                && pendingBonemeal.state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock) {
            return pendingBonemeal;
        }
        for (MicroEntry e : entries) {
            if (e.state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock) return e;
        }
        return null;
    }

    /** Bonemeal a scaled crop/sapling: growers rebuild at scale (capture), crops
     *  advance in place through the sink — same split as random-tick growth. */
    public void bonemealEntry(ServerLevel server, MicroEntry e, RandomSource random) {
        net.minecraft.world.level.block.BonemealableBlock bmb =
                (net.minecraft.world.level.block.BonemealableBlock) e.state.getBlock();
        Runnable action = () -> bmb.performBonemeal(server, random, worldPosition, e.state);
        if (gulliverblocks.common.GrowthCapture.isGrower(e.state)) {
            captureGrow(server, e, action);
        } else {
            EntryWriteGuard.run(server, worldPosition, sinkFor(e), action);
        }
    }

    /** Run a grow/bonemeal action under capture and rebuild whatever it grew at
     *  this entry's 1/8 scale. */
    private void captureGrow(ServerLevel server, MicroEntry e, Runnable growAction) {
        final int sz = e.size;
        final int gx = worldPosition.getX() * ScaleMath.GRID + e.x;
        final int gy = worldPosition.getY() * ScaleMath.GRID + e.y;
        final int gz = worldPosition.getZ() * ScaleMath.GRID + e.z;
        EntryWriteGuard.CaptureEnv env = (rx, ry, rz) ->
                scaledLookup(server, gx + rx * sz, gy + ry * sz, gz + rz * sz, sz);
        java.util.Map<BlockPos, BlockState> writes = EntryWriteGuard.runCapturing(
                server, worldPosition, env, growAction);
        if (writes.isEmpty()) return;

        boolean anySolid = false;
        for (BlockState s : writes.values()) {
            if (!s.isAir()) { anySolid = true; break; }
        }
        // the growing entry is transforming (or self-destructing) — remove it
        // first, then rebuild the captured structure at scale.
        removeEntry(e, false);
        if (!anySolid) {
            markUpdated();
            return;
        }
        for (java.util.Map.Entry<BlockPos, BlockState> w : writes.entrySet()) {
            BlockState s = w.getValue();
            if (s.isAir()) continue;
            BlockPos rel = w.getKey();
            int mx = gx + rel.getX() * sz;
            int my = gy + rel.getY() * sz;
            int mz = gz + rel.getZ() * sz;
            // align to the entry's own size grid so a scaled block placed near a
            // cell edge never straddles two host cells (harmless no-op when sz==1).
            mx -= Math.floorMod(mx, sz);
            my -= Math.floorMod(my, sz);
            mz -= Math.floorMod(mz, sz);
            placeMicroScaled(server, mx, my, mz, sz, s);
        }
    }

    /** The scaled block occupying the micro cell at global-micro (mx,my,mz), or
     *  null — so a growing plant sees its own already-placed segments (correct
     *  vanilla height/adjacency at scale). */
    private static BlockState scaledLookup(ServerLevel server, int mx, int my, int mz, int sz) {
        BlockPos cell = new BlockPos(Math.floorDiv(mx, ScaleMath.GRID),
                Math.floorDiv(my, ScaleMath.GRID), Math.floorDiv(mz, ScaleMath.GRID));
        MicroHostBlockEntity h = MicroHostBlock.host(server, cell);
        if (h == null) return null;
        double u = 1.0 / ScaleMath.GRID;
        Vec3 center = new Vec3(
                (Math.floorMod(mx, ScaleMath.GRID) + sz / 2.0) * u,
                (Math.floorMod(my, ScaleMath.GRID) + sz / 2.0) * u,
                (Math.floorMod(mz, ScaleMath.GRID) + sz / 2.0) * u);
        MicroEntry hit = h.entryAt(center);
        return hit != null ? hit.state : null;
    }

    /** Place one scaled block as a micro entry at global-micro (mx,my,mz),
     *  creating a host cell if the target cell has none. Skips silently when the
     *  cell is blocked by a real block or the micro slot is already occupied. */
    /** Remove the entry occupying the global-micro cell (mx,my,mz) of any host,
     *  without dropping it — for tearing down the paired half of a scaled door/bed. */
    public static void removeMicroAt(Level level, int mx, int my, int mz, int size) {
        BlockPos cell = new BlockPos(Math.floorDiv(mx, ScaleMath.GRID),
                Math.floorDiv(my, ScaleMath.GRID), Math.floorDiv(mz, ScaleMath.GRID));
        MicroHostBlockEntity h = MicroHostBlock.host(level, cell);
        if (h == null) return;
        double u = 1.0 / ScaleMath.GRID;
        Vec3 center = new Vec3(
                (Math.floorMod(mx, ScaleMath.GRID) + size / 2.0) * u,
                (Math.floorMod(my, ScaleMath.GRID) + size / 2.0) * u,
                (Math.floorMod(mz, ScaleMath.GRID) + size / 2.0) * u);
        MicroEntry hit = h.entryAt(center);
        if (hit != null) {
            h.removeEntry(hit, false);
            if (h.isEmpty()) level.removeBlock(cell, false);
        }
    }

    /** Whether a scaled entry could be placed at the global-micro cell (mx,my,mz):
     *  an existing host has the slot free, or the world cell is air/replaceable. */
    public static boolean canPlaceMicroScaled(Level level, int mx, int my, int mz, int size) {
        BlockPos cell = new BlockPos(Math.floorDiv(mx, ScaleMath.GRID),
                Math.floorDiv(my, ScaleMath.GRID), Math.floorDiv(mz, ScaleMath.GRID));
        MicroHostBlockEntity h = MicroHostBlock.host(level, cell);
        if (h != null) {
            return h.canPlace(Math.floorMod(mx, ScaleMath.GRID), Math.floorMod(my, ScaleMath.GRID),
                    Math.floorMod(mz, ScaleMath.GRID), size);
        }
        BlockState cs = level.getBlockState(cell);
        return cs.isAir() || cs.canBeReplaced();
    }

    public static void placeMicroScaled(ServerLevel server, int mx, int my, int mz,
                                        int size, BlockState state) {
        BlockPos cell = new BlockPos(Math.floorDiv(mx, ScaleMath.GRID),
                Math.floorDiv(my, ScaleMath.GRID), Math.floorDiv(mz, ScaleMath.GRID));
        int lx = Math.floorMod(mx, ScaleMath.GRID);
        int ly = Math.floorMod(my, ScaleMath.GRID);
        int lz = Math.floorMod(mz, ScaleMath.GRID);
        MicroHostBlockEntity h = MicroHostBlock.host(server, cell);
        if (h == null) {
            BlockState cs = server.getBlockState(cell);
            if (!cs.isAir() && !cs.canBeReplaced()) return; // a real block is in the way
            server.setBlock(cell, GBBlocks.MICRO_HOST.defaultBlockState(), 3);
            h = MicroHostBlock.host(server, cell);
            if (h == null) return;
        }
        if (!h.canPlace(lx, ly, lz, size)) return; // slot already taken — skip
        h.addEntry(lx, ly, lz, size, state, null);
    }

    // ------------------------------------------------------------ removal

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide()) {
            for (MicroEntry e : List.copyOf(entries)) {
                dropGuestContentsOf(e);
            }
        }
    }

    // ------------------------------------------------------------ light + sync

    public int computeLight() {
        int light = 0;
        for (MicroEntry e : entries) {
            light = Math.max(light, e.state.getLightEmission());
        }
        for (int i = 0; i < 512; i++) {
            if (lava[i] != 0) {
                light = Math.max(light, 10);
                break;
            }
        }
        return light;
    }

    public void markUpdated() {
        invalidateShapes();
        setChanged();
        if (level == null) return;
        BlockState cur = getBlockState();
        int light = computeLight();
        if (cur.hasProperty(MicroHostBlock.LIGHT) && cur.getValue(MicroHostBlock.LIGHT) != light) {
            level.setBlock(worldPosition, cur.setValue(MicroHostBlock.LIGHT, light), 3);
        } else {
            level.sendBlockUpdated(worldPosition, cur, cur, 3);
        }
        if (!level.isClientSide()) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock(), null);
        }
    }

    // ------------------------------------------------------------ persist

    @Override
    public void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        snapshotGuests();
        ValueOutput.ValueOutputList list = out.childrenList("entries");
        for (MicroEntry e : entries) {
            e.save(list.addChild());
        }
        out.putIntArray("water", packFluid(water));
        out.putIntArray("lava", packFluid(lava));
    }

    @Override
    public void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        for (MicroEntry e : entries) {
            if (e.guest != null) e.guest.setRemoved();
        }
        entries.clear();
        for (ValueInput child : in.childrenListOrEmpty("entries")) {
            entries.add(MicroEntry.load(child));
        }
        unpackFluid(in.getIntArray("water").orElse(new int[0]), water);
        unpackFluid(in.getIntArray("lava").orElse(new int[0]), lava);
        invalidateShapes();
    }

    /** Pack 512 fluid bytes into 128 ints (there is no putByteArray on ValueOutput). */
    private static int[] packFluid(byte[] fluid) {
        int[] out = new int[128];
        for (int i = 0; i < 128; i++) {
            out[i] = (fluid[i * 4] & 0xFF)
                    | ((fluid[i * 4 + 1] & 0xFF) << 8)
                    | ((fluid[i * 4 + 2] & 0xFF) << 16)
                    | ((fluid[i * 4 + 3] & 0xFF) << 24);
        }
        return out;
    }

    private static void unpackFluid(int[] in, byte[] fluid) {
        for (int i = 0; i < 128; i++) {
            int v = i < in.length ? in[i] : 0;
            fluid[i * 4] = (byte) v;
            fluid[i * 4 + 1] = (byte) (v >> 8);
            fluid[i * 4 + 2] = (byte) (v >> 16);
            fluid[i * 4 + 3] = (byte) (v >> 24);
        }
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
