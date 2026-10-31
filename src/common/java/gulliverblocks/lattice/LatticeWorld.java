package gulliverblocks.lattice;

import gulliverblocks.GBConfig;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.CellStore.Write;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * One world dimension with its lattice levels: the ownership octree over
 * them, the guard every vanilla write into a lattice level passes, and the
 * work deferred to the end of the server tick (repairs, coalescing).
 */
public final class LatticeWorld {
    private static final Map<ServerLevel, LatticeWorld> WORLDS = new WeakHashMap<>();
    /** Guard decisions on coarse lattices, recorded for the self-test's diagnostics. */
    public static final List<String> DEBUG = new ArrayList<>();

    private final ServerLevel level;
    private final int minLattice, maxLattice;
    private final LatticeLevel[] lattices;
    private final LatticeGeometry[] geometries;
    private final LevelCellStore store;
    private final LatticeOctree<BlockState> octree;
    private final LinkedHashSet<Cell> dirty = new LinkedHashSet<>();
    private final List<Repair> repairs = new ArrayList<>();
    private int splitsLeft;

    private record Repair(Cell cell, boolean wasSplit) {
    }

    private LatticeWorld(ServerLevel level) {
        this.level = level;
        this.minLattice = GBConfig.INSTANCE.minLattice;
        this.maxLattice = GBConfig.INSTANCE.maxLattice;
        this.lattices = new LatticeLevel[maxLattice - minLattice + 1];
        this.geometries = new LatticeGeometry[lattices.length];
        for (int k = minLattice; k <= maxLattice; k++) {
            if (k != 0) geometries[k - minLattice] = LatticeGeometry.compute(level.dimensionType(), k);
        }
        this.store = new LevelCellStore(this);
        this.octree = new LatticeOctree<>(store);
        this.splitsLeft = GBConfig.INSTANCE.splitsPerTick;
    }

    /** The lattice world of a world dimension. Lattice levels themselves have none. */
    public static LatticeWorld of(ServerLevel level) {
        if (level instanceof LatticeLevel l) level = l.parent();
        return WORLDS.computeIfAbsent(level, LatticeWorld::new);
    }

    static @Nullable LatticeWorld existing(ServerLevel level) {
        return WORLDS.get(level);
    }

    static Iterable<LatticeWorld> all() {
        return List.copyOf(WORLDS.values());
    }

    static void clearAll() {
        WORLDS.clear();
    }

    public ServerLevel level() {
        return level;
    }

    public int minLattice() {
        return minLattice;
    }

    public int maxLattice() {
        return maxLattice;
    }

    public LatticeOctree<BlockState> octree() {
        return octree;
    }

    public @Nullable LatticeGeometry geometry(int k) {
        if (k < minLattice || k > maxLattice || k == 0) return null;
        LatticeLevel l = lattices[k - minLattice];
        return l != null ? l.geometry() : geometries[k - minLattice];
    }

    public @Nullable LatticeLevel lattice(int k) {
        if (k < minLattice || k > maxLattice || k == 0) return null;
        return lattices[k - minLattice];
    }

    /** The lattice level, created on first use. Null when this dimension can't have lattice k. */
    public @Nullable LatticeLevel latticeOrCreate(int k) {
        LatticeLevel l = lattice(k);
        if (l != null || k < minLattice || k > maxLattice || k == 0) return l;
        LatticeGeometry g = geometries[k - minLattice];
        if (g == null) return null;
        l = LatticeLevels.create(level, new LatticeIndex(level.dimension(), g));
        lattices[k - minLattice] = l;
        return l;
    }

    /** Adopts a lattice level loaded from disk at server start. */
    void adopt(LatticeLevel l) {
        int k = l.lattice();
        if (k < minLattice || k > maxLattice) return;
        lattices[k - minLattice] = l;
    }

    List<LatticeLevel> latticeLevels() {
        List<LatticeLevel> out = new ArrayList<>();
        for (LatticeLevel l : lattices) if (l != null) out.add(l);
        return out;
    }

    // ------------------------------------------------------------------ operations (commands, tools)

    /** Places with the octree's rules; null when done, else the reason. */
    public @Nullable String place(int k, int x, int y, int z, BlockState state, boolean force) {
        return octree.place(k, x, y, z, state, force);
    }

    public @Nullable String remove(int k, int x, int y, int z) {
        return octree.remove(k, x, y, z);
    }

    public Info<BlockState> classify(int k, int x, int y, int z) {
        return octree.classify(k, x, y, z);
    }

    public List<String> verify(Box box) {
        return octree.verify(box);
    }

    /** World box written since the last call (for self-checks). */
    public @Nullable Box takeTouched() {
        Box b = store.touched;
        store.touched = null;
        return b;
    }

    // ------------------------------------------------------------------ the guard

    /**
     * A write into a lattice level by anything but the octree (vanilla block
     * logic running there). It goes through when the lattice owns the cell.
     * Fine content may also claim a cell covered by coarse air: the air is
     * split down to make room (DESIGN.md 6.5, flow-driven splitting). A big
     * block may appear only where its whole volume is empty.
     */
    boolean vanillaWrite(LatticeLevel l, BlockPos pos, BlockState state, int flags, int limit) {
        if (LatticeMarkerBlock.is(state)) return false;
        int k = l.lattice();
        int x = pos.getX(), y = l.geometry().toAbsY(pos.getY()), z = pos.getZ();
        if (!l.geometry().holdsAbsY(y)) return false;
        Cell cell = new Cell(k, x, y, z);
        if (k < 0) {
            Cell parent = cell.ancestor(k + 1);
            if (store.isSplit(store.get(parent.k(), parent.x(), parent.y(), parent.z()))) {
                if (LatticeMarkerBlock.is(l.getBlockState(pos))) return false;
                boolean ok = l.rawSetBlock(pos, state, flags, limit);
                if (ok) dirty.add(cell);
                return ok;
            }
            if (state.isAir()) return false;
            Info<BlockState> info = octree.classify(k, x, y, z);
            if (info.kind() != Kind.COVERED || info.owner().k() > 0 || !info.state().isAir()) return false;
            int splits = info.owner().k() - k;
            if (splitsLeft < splits) return false;
            splitsLeft -= splits;
            for (int j = info.owner().k(); j > k; j--) octree.split(cell.ancestor(j), store.air());
            boolean ok = l.rawSetBlock(pos, state, flags, limit);
            dirty.add(cell);
            return ok;
        }
        BlockState cur = l.readStored(x, pos.getY(), z);
        if (gulliverblocks.debug.SelfTest.ENABLED && DEBUG.size() < 40) DEBUG.add(cell + " " + cur + " -> " + state);
        if (!cur.isAir()) {
            boolean ok = l.rawSetBlock(pos, state, flags, limit);
            if (ok && state.isAir()) uncover(cell);
            return ok;
        }
        if (state.isAir()) return false;
        if (octree.coarseOwner(cell) != null || !volumeEmpty(cell)) return false;
        Box vol = cell.box();
        for (int wx = vol.minX(); wx < vol.maxX(); wx++)
            for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++) store.set(0, wx, wy, wz, store.cover(), Write.PLACE);
        return l.rawSetBlock(pos, state, flags, limit);
    }

    private boolean volumeEmpty(Cell big) {
        Box vol = big.box();
        boolean[] empty = {true};
        for (int j = big.k() - 1; j >= 1 && empty[0]; j--) {
            store.forEachStored(j, vol, (x, y, z, st) -> empty[0] = false);
        }
        for (int wx = vol.minX(); wx < vol.maxX() && empty[0]; wx++)
            for (int wy = vol.minY(); wy < vol.maxY() && empty[0]; wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ() && empty[0]; wz++)
                    if (!store.inRange(0, wx, wy, wz) || !store.get(0, wx, wy, wz).isAir()) empty[0] = false;
        return empty[0];
    }

    private void uncover(Cell big) {
        Box vol = big.box();
        for (int wx = vol.minX(); wx < vol.maxX(); wx++)
            for (int wy = vol.minY(); wy < vol.maxY(); wy++)
                for (int wz = vol.minZ(); wz < vol.maxZ(); wz++)
                    if (store.isCover(store.get(0, wx, wy, wz))) store.set(0, wx, wy, wz, store.air(), Write.PLACE);
    }

    // ------------------------------------------------------------------ repairs and the end of the tick

    /** A marker was overwritten by something other than the octree (a command, a mod, a direct chunk write). */
    public static void onMarkerOverwritten(ServerLevel where, BlockPos pos, BlockState old) {
        of(where).markerOverwritten(where, pos, old);
    }

    private void markerOverwritten(ServerLevel where, BlockPos pos, BlockState old) {
        if (where instanceof LatticeLevel l) {
            if (old.getBlock() != GBBlocks.SPLIT) return;
            repairs.add(new Repair(new Cell(l.lattice(), pos.getX(), l.geometry().toAbsY(pos.getY()), pos.getZ()), true));
        } else {
            repairs.add(new Repair(new Cell(0, pos.getX(), pos.getY(), pos.getZ()), old.getBlock() == GBBlocks.SPLIT));
        }
    }

    void endOfTick() {
        splitsLeft = GBConfig.INSTANCE.splitsPerTick;
        settle();
    }

    /** Runs the deferred repairs and coalescing now (the end of every tick does it too). */
    public void settle() {
        if (repairs.isEmpty() && dirty.isEmpty()) return;
        List<Repair> todo = List.copyOf(repairs);
        repairs.clear();
        for (Repair r : todo) octree.repairOverwritten(r.cell(), r.wasSplit());
        List<Cell> cells = new ArrayList<>(dirty);
        dirty.clear();
        cells.sort(Comparator.comparingInt(Cell::k));
        for (Cell c : cells) octree.coalesce(c);
    }
}
