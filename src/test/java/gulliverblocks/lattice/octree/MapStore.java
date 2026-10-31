package gulliverblocks.lattice.octree;

import java.util.HashMap;
import java.util.Map;

/**
 * In-memory {@link CellStore} for the tests. Cells are bucketed by the
 * world block (fine and world lattices) or by the cell itself (coarse
 * lattices), so a box query only touches the buckets inside the box.
 * Every write grows {@link #touched}, the box a test verifies afterwards.
 */
final class MapStore implements CellStore<MapStore.T> {
    enum T {
        AIR, CAVE_AIR, SPLIT, COVER, STONE, DIRT, WATER, GRASS, TORCH, CHEST;

        boolean divisible() {
            return this == AIR || this == CAVE_AIR || this == STONE || this == DIRT || this == WATER;
        }

        boolean replaceable() {
            return this == AIR || this == CAVE_AIR || this == WATER || this == GRASS;
        }
    }

    private final int min, max, worldMinY, worldMaxY;
    private final Map<Long, Map<Long, T>>[] lattices;
    Box touched;
    long writes;

    @SuppressWarnings("unchecked")
    MapStore(int min, int max, int worldMinY, int worldMaxY) {
        this.min = min;
        this.max = max;
        this.worldMinY = worldMinY;
        this.worldMaxY = worldMaxY;
        this.lattices = new Map[max - min + 1];
        for (int i = 0; i < lattices.length; i++) lattices[i] = new HashMap<>();
    }

    static long pack(int x, int y, int z) {
        return ((long) (x & 0x1FFFFF) << 42) | ((long) (y & 0x1FFFFF) << 21) | (z & 0x1FFFFF);
    }

    static int unpack(long v, int shift) {
        return (int) ((v >> shift) << 43 >> 43);
    }

    private static long bucket(int k, int x, int y, int z) {
        return k > 0 ? pack(x, y, z) : pack(x >> -k, y >> -k, z >> -k);
    }

    @Override
    public int minLattice() {
        return min;
    }

    @Override
    public int maxLattice() {
        return max;
    }

    @Override
    public T get(int k, int x, int y, int z) {
        Map<Long, T> b = lattices[k - min].get(bucket(k, x, y, z));
        if (b == null) return T.AIR;
        return b.getOrDefault(pack(x, y, z), T.AIR);
    }

    @Override
    public void set(int k, int x, int y, int z, T state, Write kind) {
        if (!inRange(k, x, y, z)) throw new IllegalStateException("write out of range " + k + " " + x + " " + y + " " + z);
        writes++;
        Box b = Box.ofCell(k, x, y, z);
        touched = touched == null ? b : touched.union(b);
        long key = bucket(k, x, y, z);
        Map<Long, Map<Long, T>> lat = lattices[k - min];
        if (state == T.AIR) {
            Map<Long, T> m = lat.get(key);
            if (m != null) {
                m.remove(pack(x, y, z));
                if (m.isEmpty()) lat.remove(key);
            }
            return;
        }
        lat.computeIfAbsent(key, kk -> new HashMap<>()).put(pack(x, y, z), state);
    }

    @Override
    public boolean inRange(int k, int x, int y, int z) {
        Box b = Box.ofCell(k, x, y, z);
        return b.minY() >= worldMinY && b.maxY() <= worldMaxY;
    }

    @Override
    public void forEachStored(int k, Box world, Visitor<T> visitor) {
        Map<Long, Map<Long, T>> lat = lattices[k - min];
        if (k > 0) {
            for (int x = Box.cellMin(k, world.minX()); x <= Box.cellMax(k, world.maxX()); x++)
                for (int y = Box.cellMin(k, world.minY()); y <= Box.cellMax(k, world.maxY()); y++)
                    for (int z = Box.cellMin(k, world.minZ()); z <= Box.cellMax(k, world.maxZ()); z++) {
                        T t = get(k, x, y, z);
                        if (t != T.AIR) visitor.visit(x, y, z, t);
                    }
            return;
        }
        for (int bx = world.minX(); bx < world.maxX(); bx++)
            for (int by = world.minY(); by < world.maxY(); by++)
                for (int bz = world.minZ(); bz < world.maxZ(); bz++) {
                    Map<Long, T> m = lat.get(pack(bx, by, bz));
                    if (m == null) continue;
                    for (Map.Entry<Long, T> e : Map.copyOf(m).entrySet()) {
                        long p = e.getKey();
                        visitor.visit(unpack(p, 42), unpack(p, 21), unpack(p, 0), e.getValue());
                    }
                }
    }

    int storedCount(int k) {
        int n = 0;
        for (Map<Long, T> m : lattices[k - min].values()) n += m.size();
        return n;
    }

    @Override
    public T air() {
        return T.AIR;
    }

    @Override
    public T split() {
        return T.SPLIT;
    }

    @Override
    public T cover() {
        return T.COVER;
    }

    @Override
    public boolean isAir(T state) {
        return state == T.AIR || state == T.CAVE_AIR;
    }

    @Override
    public boolean isSplit(T state) {
        return state == T.SPLIT;
    }

    @Override
    public boolean isCover(T state) {
        return state == T.COVER;
    }

    @Override
    public boolean divisible(T state) {
        return state.divisible();
    }

    @Override
    public boolean replaceable(T state) {
        return state.replaceable();
    }
}
