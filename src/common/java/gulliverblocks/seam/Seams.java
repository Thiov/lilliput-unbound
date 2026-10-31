package gulliverblocks.seam;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What markers present at the seams (DESIGN.md 6.1–6.4, 6.8): a split cell
 * is the aggregate of its children, a cover the slice of its owner — shapes
 * (collision, outline, support), redstone signals, comparator output, and
 * neighbour changes forwarded across the seam. All of it is computed from
 * the cells themselves, in the asking lattice's units.
 */
public final class Seams {
    public enum Kind {
        COLLISION, OUTLINE, SUPPORT;

        VoxelShape of(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return switch (this) {
                case COLLISION -> state.getCollisionShape(level, pos, ctx);
                case OUTLINE -> state.getShape(level, pos, ctx);
                case SUPPORT -> state.getBlockSupportShape(level, pos);
            };
        }
    }

    /** Forwarding across seams can bounce between levels; this bounds it. */
    private static final int MAX_DEPTH = 24;
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** Slices of owner shapes, by owner state, lattice gap and sub-cube (states are immutable, so never stale). */
    private static final Map<SliceKey, VoxelShape> SLICES = new HashMap<>();

    private record SliceKey(BlockState owner, Kind kind, int gap, int sx, int sy, int sz) {
    }

    private Seams() {}

    /** Where a marker stands: its lattice world and absolute cell. Null where that can't be known (client, region views). */
    public record Site(LatticeWorld world, Cell cell) {
    }

    public static @Nullable Site site(BlockGetter level, BlockPos pos) {
        if (level instanceof LatticeLevel l) {
            return new Site(LatticeWorld.of(l.parent()),
                    new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ())));
        }
        if (level instanceof ServerLevel s) return new Site(LatticeWorld.of(s), new Cell(0, pos.getX(), pos.getY(), pos.getZ()));
        return null;
    }

    private static boolean enter() {
        int[] d = DEPTH.get();
        if (d[0] >= MAX_DEPTH) return false;
        d[0]++;
        return true;
    }

    private static void leave() {
        DEPTH.get()[0]--;
    }

    // ------------------------------------------------------------------ shapes

    public static VoxelShape shape(boolean split, BlockGetter level, BlockPos pos, CollisionContext ctx, Kind kind) {
        Site s = site(level, pos);
        if (s == null || !enter()) return Shapes.empty();
        try {
            return split ? splitShape(s.world(), s.cell(), ctx, kind) : coverShape(s.world(), s.cell(), ctx, kind);
        } finally {
            leave();
        }
    }

    private static VoxelShape splitShape(LatticeWorld w, Cell cell, CollisionContext ctx, Kind kind) {
        if (cell.k() - 1 < w.minLattice()) return Shapes.empty();
        boolean cacheable = kind == Kind.SUPPORT || ctx == CollisionContext.empty();
        if (cacheable) {
            VoxelShape cached = w.cachedShape(cell, kind.ordinal());
            if (cached != null) return cached;
        }
        VoxelShape out = Shapes.empty();
        for (int i = 0; i < 8; i++) {
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            VoxelShape cs = kind.of(at.state(), at.level(), at.pos(), ctx);
            if (cs.isEmpty()) continue;
            double ox = (i & 1) * 0.5, oy = ((i >> 1) & 1) * 0.5, oz = ((i >> 2) & 1) * 0.5;
            VoxelShape[] acc = {out};
            cs.forAllBoxes((x1, y1, z1, x2, y2, z2) -> acc[0] = Shapes.joinUnoptimized(acc[0],
                    Shapes.box(ox + x1 * 0.5, oy + y1 * 0.5, oz + z1 * 0.5, ox + x2 * 0.5, oy + y2 * 0.5, oz + z2 * 0.5), BooleanOp.OR));
            out = acc[0];
        }
        out = out.optimize();
        if (cacheable) w.cacheShape(cell, kind.ordinal(), out);
        return out;
    }

    private static VoxelShape coverShape(LatticeWorld w, Cell cell, CollisionContext ctx, Kind kind) {
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() != LatticeOctree.Kind.COVERED) return Shapes.empty();
        BlockState owner = info.state();
        if (owner.isAir() || LatticeMarkerBlock.is(owner)) return Shapes.empty();
        Cell o = info.owner();
        int gap = o.k() - cell.k();
        int f = 1 << gap;
        int sx = cell.x() - (o.x() << gap), sy = cell.y() - (o.y() << gap), sz = cell.z() - (o.z() << gap);
        boolean cacheable = !((gulliverblocks.mixin.BlockBehaviourAccessor) owner.getBlock()).gb$dynamicShape()
                && !owner.hasOffsetFunction() && (kind == Kind.SUPPORT || ctx == CollisionContext.empty());
        SliceKey key = cacheable ? new SliceKey(owner, kind, gap, sx, sy, sz) : null;
        if (key != null) {
            VoxelShape cached = SLICES.get(key);
            if (cached != null) return cached;
        }
        LatticeWorld.At at = w.at(o);
        if (at == null) return Shapes.empty();
        VoxelShape os = kind.of(owner, at.level(), at.pos(), ctx);
        double lo = 1.0D / f;
        double bx = sx * lo, by = sy * lo, bz = sz * lo;
        VoxelShape[] acc = {Shapes.empty()};
        os.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
            double ax1 = Math.max(x1, bx), ay1 = Math.max(y1, by), az1 = Math.max(z1, bz);
            double ax2 = Math.min(x2, bx + lo), ay2 = Math.min(y2, by + lo), az2 = Math.min(z2, bz + lo);
            if (ax2 <= ax1 || ay2 <= ay1 || az2 <= az1) return;
            acc[0] = Shapes.joinUnoptimized(acc[0], Shapes.box((ax1 - bx) * f, (ay1 - by) * f, (az1 - bz) * f,
                    (ax2 - bx) * f, (ay2 - by) * f, (az2 - bz) * f), BooleanOp.OR);
        });
        VoxelShape out = acc[0].optimize();
        if (key != null) {
            if (SLICES.size() > 65536) SLICES.clear();
            SLICES.put(key, out);
        }
        return out;
    }

    // ------------------------------------------------------------------ redstone and comparators (ports, 6.4)

    /**
     * Signal out of a marker towards the block asking (vanilla's direction: from the asker to this block).
     * A split cell gives the strongest signal its children on the facing side give; a cover gives its owner's.
     */
    public static int signal(boolean split, BlockGetter level, BlockPos pos, Direction direction, boolean direct) {
        Site s = site(level, pos);
        if (s == null || !enter()) return 0;
        try {
            LatticeWorld w = s.world();
            if (split) {
                int[] best = {0};
                faceCells(w, s.cell(), direction, at -> {
                    int v = direct ? at.level().getDirectSignal(at.pos(), direction) : at.level().getSignal(at.pos(), direction);
                    if (v > best[0]) best[0] = v;
                });
                return best[0];
            }
            LatticeWorld.At o = w.ownerOf(s.cell());
            if (o == null) return 0;
            return direct ? o.level().getDirectSignal(o.pos(), direction) : o.level().getSignal(o.pos(), direction);
        } finally {
            leave();
        }
    }

    public static int analog(boolean split, Level level, BlockPos pos, Direction direction) {
        Site s = site(level, pos);
        if (s == null || !enter()) return 0;
        try {
            LatticeWorld w = s.world();
            if (split) {
                int[] best = {0};
                faceCells(w, s.cell(), direction, at -> {
                    if (at.state().hasAnalogOutputSignal()) {
                        best[0] = Math.max(best[0], at.state().getAnalogOutputSignal(at.level(), at.pos(), direction));
                    }
                });
                return best[0];
            }
            LatticeWorld.At o = w.ownerOf(s.cell());
            if (o == null || !o.state().hasAnalogOutputSignal()) return 0;
            return o.state().getAnalogOutputSignal(o.level(), o.pos(), direction);
        } finally {
            leave();
        }
    }

    /** Owned, non-air cells of a split cell on the side facing the asker (the asker is at pos - direction). */
    private static void faceCells(LatticeWorld w, Cell cell, Direction direction, Consumer<LatticeWorld.At> out) {
        if (cell.k() - 1 < w.minLattice()) return;
        int axis = direction.getAxis().ordinal();
        int bit = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1;
        for (int i = 0; i < 8; i++) {
            if (((i >> axis) & 1) != bit) continue;
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            if (at.state().getBlock() instanceof LatticeMarkerBlock m && m.isSplit()) faceCells(w, c, direction, out);
            else out.accept(at);
        }
    }

    // ------------------------------------------------------------------ neighbour changes (ports, 6.3)

    /**
     * A neighbour of a marker changed. A split cell tells its owned cells on its
     * surface; a cover tells its owner.
     */
    public static void neighborChanged(boolean split, Level level, BlockPos pos, Block block) {
        Site s = site(level, pos);
        if (s == null || !enter()) return;
        try {
            LatticeWorld w = s.world();
            if (split) {
                surface(w, s.cell(), s.cell(), at -> at.level().neighborChanged(at.pos(), block, null));
            } else {
                LatticeWorld.At o = w.ownerOf(s.cell());
                if (o != null) o.level().neighborChanged(o.pos(), block, null);
            }
        } finally {
            leave();
        }
    }

    private static void surface(LatticeWorld w, Cell top, Cell cell, Consumer<LatticeWorld.At> out) {
        if (cell.k() - 1 < w.minLattice()) return;
        int shift = top.k() - (cell.k() - 1);
        int max = (1 << shift) - 1;
        for (int i = 0; i < 8; i++) {
            Cell c = cell.child(i);
            int lx = c.x() - (top.x() << shift), ly = c.y() - (top.y() << shift), lz = c.z() - (top.z() << shift);
            if (lx != 0 && ly != 0 && lz != 0 && lx != max && ly != max && lz != max) continue;
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            if (at.state().getBlock() instanceof LatticeMarkerBlock m && m.isSplit()) surface(w, top, c, out);
            else out.accept(at);
        }
    }

    // ------------------------------------------------------------------ properties

    /** What a cover of this owner, at this sub-cube, presents (6.1, 6.5). */
    public static MarkerProps sliceProps(BlockState owner, int gap, int subY) {
        int opacity = owner.getLightDampening();
        int light = owner.getLightEmission();
        var fluid = owner.getFluidState();
        int code = 0;
        if (!fluid.isEmpty()) {
            boolean full = fluid.isSource() || fluid.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING);
            double surface = full ? 1.0D : fluid.getAmount() / 9.0D;
            double bottom = subY / (double) (1 << gap);
            // A slice is a source only where the coarse cell is one: flowing fluid never makes sources across a seam (P5, D70).
            if (bottom < surface) code = MarkerProps.encode(fluid.getType() instanceof net.minecraft.world.level.material.FlowingFluid ff
                    ? (fluid.isSource() ? ff.getSource(false) : ff.getFlowing(8, true)) : fluid);
        }
        return new MarkerProps(opacity, light, code);
    }

    /** What a split cell presents: the aggregate of its children (6.2). */
    public static MarkerProps aggregate(BlockState[] children) {
        int opacity = 15, light = 0;
        int[] volume = new int[3];
        int sources = 0;
        for (BlockState c : children) {
            int o, l;
            var f = c.getFluidState();
            if (c.getBlock() instanceof LatticeMarkerBlock) {
                o = c.getValue(LatticeMarkerBlock.OPACITY);
                l = c.getValue(LatticeMarkerBlock.LIGHT);
                f = MarkerProps.decode(c.getValue(LatticeMarkerBlock.FLUID));
            } else {
                o = c.getLightDampening();
                l = c.getLightEmission();
            }
            opacity = Math.min(opacity, o);
            light = Math.max(light, l);
            if (!f.isEmpty()) {
                int type = f.getType().isSame(net.minecraft.world.level.material.Fluids.LAVA) ? 2 : 1;
                boolean full = f.isSource() || f.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING);
                volume[type] += full ? 8 : f.getAmount();
                if (f.isSource()) sources++;
            }
        }
        int type = volume[2] > volume[1] ? 2 : (volume[1] > 0 ? 1 : 0);
        int code = 0;
        if (type != 0) {
            int amount = Math.round(volume[type] / 8.0F);
            net.minecraft.world.level.material.FlowingFluid ff = type == 2 ? net.minecraft.world.level.material.Fluids.LAVA
                    : net.minecraft.world.level.material.Fluids.WATER;
            if (sources == 8) code = MarkerProps.encode(ff.getSource(false));
            else if (amount > 0) code = MarkerProps.encode(ff.getFlowing(Math.min(7, amount), false));
        }
        return new MarkerProps(opacity, light >> 1, code);
    }
}
