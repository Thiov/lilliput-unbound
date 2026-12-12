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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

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

        public VoxelShape of(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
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

    /**
     * Slices of owner shapes, by owner state, lattice gap and sub-cube (states are immutable, so never stale).
     * Shared by the server and the client thread of a singleplayer game.
     */
    private static final Map<SliceKey, VoxelShape> SLICES = new ConcurrentHashMap<>();

    private record SliceKey(BlockState owner, Kind kind, int gap, int sx, int sy, int sz) {
    }

    private Seams() {}

    /**
     * Marker shapes where {@link #site} can't answer: the client's world and
     * client lattice levels (gulliverblocks.client.ClientSeams, D242). Null
     * from the source means "not a level it knows" (region views).
     */
    public interface ShapeSource {
        @Nullable VoxelShape shape(boolean split, BlockGetter level, BlockPos pos, CollisionContext ctx, Kind kind);
    }

    /** Set by the client entry point; a dedicated server never has one. */
    public static volatile @Nullable ShapeSource client;

    /** The client's stored state of an absolute cell (ClientSeams), or null where it has none. */
    public interface StateSource {
        @Nullable BlockState state(Cell cell);
    }

    public static volatile @Nullable StateSource clientStates;

    /**
     * The real block at a world point, looked for down to lattice {@code finest} (D286): through split
     * markers into the finer lattices, as far as the body's own lattice. The world's block where nothing
     * finer is (or the lattice isn't known on this side).
     */
    public static BlockState fineStateAt(Level level, double x, double y, double z, int finest) {
        BlockPos p = BlockPos.containing(x, y, z);
        BlockState state = level.getBlockState(p);
        if (finest >= 0 || !(state.getBlock() instanceof LatticeMarkerBlock m) || !m.isSplit()) return state;
        LatticeWorld w = level instanceof ServerLevel s && !(s instanceof LatticeLevel) ? LatticeWorld.of(s) : null;
        StateSource c = clientStates;
        for (int k = -1; k >= finest; k--) {
            double inv = Math.scalb(1.0D, -k);
            Cell cell = new Cell(k, (int) Math.floor(x * inv), (int) Math.floor(y * inv), (int) Math.floor(z * inv));
            BlockState at;
            if (w != null) {
                if (k < w.minLattice()) return state;
                LatticeWorld.At a = w.at(cell);
                at = a == null ? null : a.state();
            } else {
                at = c == null ? null : c.state(cell);
            }
            if (at == null) return state;
            state = at;
            if (!(state.getBlock() instanceof LatticeMarkerBlock mk) || !mk.isSplit()) return state;
        }
        return state;
    }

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

    static boolean enter() {
        int[] d = DEPTH.get();
        if (d[0] >= MAX_DEPTH) return false;
        d[0]++;
        return true;
    }

    static void leave() {
        DEPTH.get()[0]--;
    }

    // ------------------------------------------------------------------ shapes

    public static VoxelShape shape(boolean split, BlockGetter level, BlockPos pos, CollisionContext ctx, Kind kind) {
        Site s = site(level, pos);
        if (s == null) {
            ShapeSource c = client;
            if (c == null || !enter()) return Shapes.empty();
            try {
                VoxelShape out = c.shape(split, level, pos, ctx, kind);
                return out == null ? Shapes.empty() : out;
            } finally {
                leave();
            }
        }
        if (!enter()) return Shapes.empty();
        try {
            return split ? splitShape(s.world(), s.cell(), ctx, kind) : coverShape(s.world(), s.cell(), ctx, kind);
        } finally {
            leave();
        }
    }

    /** Whether a split shape of this kind and context may be cached per cell (it changes only when the cells do). */
    public static boolean cacheable(CollisionContext ctx, Kind kind) {
        return kind == Kind.SUPPORT || ctx == CollisionContext.empty();
    }

    /** {@code out} with the shape of child {@code i} (bit 0 x, 1 y, 2 z) of a split cell added, in the split cell's units. */
    public static VoxelShape addChild(VoxelShape out, int i, VoxelShape child) {
        if (child.isEmpty()) return out;
        double ox = (i & 1) * 0.5, oy = ((i >> 1) & 1) * 0.5, oz = ((i >> 2) & 1) * 0.5;
        VoxelShape[] acc = {out};
        child.forAllBoxes((x1, y1, z1, x2, y2, z2) -> acc[0] = Shapes.joinUnoptimized(acc[0],
                Shapes.box(ox + x1 * 0.5, oy + y1 * 0.5, oz + z1 * 0.5, ox + x2 * 0.5, oy + y2 * 0.5, oz + z2 * 0.5), BooleanOp.OR));
        return acc[0];
    }

    /**
     * The slice of an owner's shape a cover presents: the sub-cube (sx, sy, sz)
     * of the owner's cell, {@code gap} lattices finer, in the cover's units.
     * {@code ownerShape} is asked only when the slice isn't cached; null from
     * it (the owner can't be read now) gives an empty slice that isn't cached.
     */
    public static VoxelShape slice(BlockState owner, Kind kind, CollisionContext ctx, int gap, int sx, int sy, int sz,
                                   Supplier<@Nullable VoxelShape> ownerShape) {
        boolean cacheable = !((gulliverblocks.mixin.BlockBehaviourAccessor) owner.getBlock()).gb$dynamicShape()
                && !owner.hasOffsetFunction() && cacheable(ctx, kind);
        SliceKey key = cacheable ? new SliceKey(owner, kind, gap, sx, sy, sz) : null;
        if (key != null) {
            VoxelShape cached = SLICES.get(key);
            if (cached != null) return cached;
        }
        VoxelShape os = ownerShape.get();
        if (os == null) return Shapes.empty();
        int f = 1 << gap;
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

    private static VoxelShape splitShape(LatticeWorld w, Cell cell, CollisionContext ctx, Kind kind) {
        if (cell.k() - 1 < w.minLattice()) return Shapes.empty();
        boolean cacheable = cacheable(ctx, kind);
        if (cacheable) {
            VoxelShape cached = w.cachedShape(cell, kind.ordinal());
            if (cached != null) return cached;
        }
        VoxelShape out = Shapes.empty();
        for (int i = 0; i < 8; i++) {
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            out = addChild(out, i, kind.of(at.state(), at.level(), at.pos(), ctx));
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
        int sx = cell.x() - (o.x() << gap), sy = cell.y() - (o.y() << gap), sz = cell.z() - (o.z() << gap);
        return slice(owner, kind, ctx, gap, sx, sy, sz, () -> {
            LatticeWorld.At at = w.at(o);
            return at == null ? null : kind.of(owner, at.level(), at.pos(), ctx);
        });
    }

    // ------------------------------------------------------------------ redstone and comparators (ports, 6.4)

    /**
     * Signal out of a marker towards the block asking (vanilla's direction: from the asker to this block).
     * A split cell gives the strongest signal its children on the facing side give; a cover gives its owner's.
     * A source's reach counts in its own scale (D427): a split cell's strong signal into a conductor whose power is
     * being read counts only the finer sources whose powered cell touches that read's asker, and a cover's owner is
     * read on behalf of an asker touching only the cover.
     */
    public static int signal(boolean split, BlockGetter level, BlockPos pos, Direction direction, boolean direct) {
        Site s = site(level, pos);
        if (s == null || !enter()) return 0;
        try {
            LatticeWorld w = s.world();
            if (split) {
                if (direct) {
                    int reach = SeamRedstone.reachSignal(level, pos, w, s.cell(), direction);
                    if (reach >= 0) return reach;
                }
                int[] best = {0};
                faceCells(w, s.cell(), direction, at -> {
                    int v = direct ? at.level().getDirectSignal(at.pos(), direction) : at.level().getSignal(at.pos(), direction);
                    if (v > best[0]) best[0] = v;
                });
                return best[0];
            }
            LatticeWorld.At o = w.ownerOf(s.cell());
            if (o == null) return 0;
            if (direct) return o.level().getDirectSignal(o.pos(), direction);
            return SeamRedstone.signalOf(o.level(), o.pos(), direction, s.cell());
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
                // vanilla's direction here is the face toward the asker (a comparator passes its facing reversed, D336)
                faceCells(w, s.cell(), direction.getOpposite(), at -> {
                    if (at.state().hasAnalogOutputSignal()) {
                        //#if MC >= 1.21.2
                        best[0] = Math.max(best[0], at.state().getAnalogOutputSignal(at.level(), at.pos(), direction));
                        //#else
                        //$$ best[0] = Math.max(best[0], at.state().getAnalogOutputSignal(at.level(), at.pos()));
                        //#endif
                    }
                });
                return best[0];
            }
            LatticeWorld.At o = w.ownerOf(s.cell());
            if (o == null || !o.state().hasAnalogOutputSignal()) return 0;
            //#if MC >= 1.21.2
            return o.state().getAnalogOutputSignal(o.level(), o.pos(), direction);
            //#else
            //$$ return o.state().getAnalogOutputSignal(o.level(), o.pos());
            //#endif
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
     * A neighbour of a marker changed. A split cell tells its owned cells on the face the change came from
     * (D372): vanilla tells only the six blocks touching a changed block, and only that face of a split cell
     * touches it; where the side can't be known it tells its whole surface, as before. A cover tells its owner.
     */
    //#if MC >= 1.21.2
    public static void neighborChanged(boolean split, Level level, BlockPos pos, Block block, net.minecraft.world.level.redstone.@Nullable Orientation orientation) {
    //#else
    //$$ // before 1.21.2 the update names the block that changed: a neighbour on one side is that side (D447)
    //$$ public static void neighborChanged(boolean split, Level level, BlockPos pos, Block block, @Nullable BlockPos from) {
    //#endif
        Site s = site(level, pos);
        if (s == null || !enter()) return;
        try {
            LatticeWorld w = s.world();
            if (split) {
                //#if MC >= 1.21.2
                int sides = changeSides(level, pos, block, orientation);
                //#else
                //$$ int sides = changeSides(level, pos, block, from);
                //#endif
                if (sides == 0) {
                    surface(w, s.cell(), s.cell(), at -> at.level().neighborChanged(at.pos(), block, null));
                } else {
                    for (Direction d : Direction.values()) {
                        if ((sides >> d.ordinal() & 1) != 0) SeamRedstone.face(w, s.cell(), d, (c, at) -> at.level().neighborChanged(at.pos(), block, null));
                    }
                }
            } else {
                LatticeWorld.At o = w.ownerOf(s.cell());
                if (o != null) o.level().neighborChanged(o.pos(), block, null);
            }
        } finally {
            leave();
        }
    }

    /** The neighbour update vanilla is running (CollectingNeighborUpdater's MultiNeighborUpdate): its level, source and direction. */
    private static @Nullable Level updLevel;
    private static @Nullable BlockPos updSource;
    private static @Nullable Direction updDirection;

    /**
     * Vanilla is about to tell the block at {@code source + direction} that the block at {@code source} changed
     * (mixin/MixinMultiNeighborR7R); null when that update is done. Server thread only.
     */
    public static void updating(@Nullable Level level, @Nullable BlockPos source, @Nullable Direction direction) {
        updLevel = level;
        updSource = source;
        updDirection = direction;
    }

    /**
     * The sides of a marker at {@code pos} a change came from, as bits by direction (0: not known). From the
     * neighbour update vanilla is running where it names this marker; else from an experimental-redstone
     * orientation (its front is the direction the update travels); else the sides holding a block of the
     * changed kind (a diode or observer telling the block in front of it directly).
     */
    //#if MC >= 1.21.2
    private static int changeSides(Level level, BlockPos pos, Block block, net.minecraft.world.level.redstone.@Nullable Orientation orientation) {
    //#else
    //$$ private static int changeSides(Level level, BlockPos pos, Block block, @Nullable BlockPos from) {
    //#endif
        BlockPos src = updSource;
        Direction d = updDirection;
        if (updLevel == level && src != null && d != null && pos.getX() == src.getX() + d.getStepX()
                && pos.getY() == src.getY() + d.getStepY() && pos.getZ() == src.getZ() + d.getStepZ()) {
            return 1 << d.getOpposite().ordinal();
        }
        //#if MC >= 1.21.2
        if (orientation != null) return 1 << orientation.getFront().getOpposite().ordinal();
        //#else
        //$$ if (from != null && from.distManhattan(pos) == 1)
        //$$     return 1 << Direction.fromDelta(from.getX() - pos.getX(), from.getY() - pos.getY(), from.getZ() - pos.getZ()).ordinal();
        //#endif
        it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap fronts = FRONTS.get(level);
        if (fronts != null && fronts.containsKey(pos.asLong())) {
            long v = fronts.remove(pos.asLong());
            if (v >> 3 == level.getGameTime()) return 1 << (int) (v & 7);
        }
        if (block instanceof LatticeMarkerBlock) return 0;
        int sides = 0;
        for (Direction n : Direction.values()) {
            BlockState ns = level.getBlockState(pos.relative(n));
            if (ns.is(block)) sides |= 1 << n.ordinal();
        }
        return sides;
    }

    /** Split cells a diode or observer is telling directly this tick, by position: game time << 3 | side toward it (D383). */
    private static final Map<Level, it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap> FRONTS = new java.util.WeakHashMap<>();

    /**
     * A diode or observer at {@code pos} is about to tell the block in front of it directly (vanilla's
     * updateNeighborsInFront, also when the diode is being removed). Where that block is a split cell, the side
     * toward the teller is remembered for this tick, so the split cell tells only that face even when the teller is
     * already gone (D383; mixin/MixinFrontR8R).
     */
    public static void frontUpdate(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide()) return;
        Direction f = state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
                ? state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
                : state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)
                ? state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING) : null;
        if (f == null) return;
        BlockPos target = pos.relative(f.getOpposite());
        if (!(level.getBlockState(target).getBlock() instanceof LatticeMarkerBlock m) || !m.isSplit()) return;
        it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap fronts = FRONTS.computeIfAbsent(level, l -> new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap());
        if (fronts.size() > 1024) fronts.clear();
        fronts.put(target.asLong(), level.getGameTime() << 3 | f.ordinal());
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

    /**
     * What a cover of this owner, at this sub-cube, presents (6.1, 6.5). {@code sameAbove}: the owner's cell above holds
     * the same fluid, so its fluid fills the whole cell (vanilla's FlowingFluid.getHeight).
     */
    public static MarkerProps sliceProps(BlockState owner, int gap, int subY, boolean sameAbove) {
        int opacity = owner.getLightDampening();
        int light = owner.getLightEmission();
        return new MarkerProps(opacity, light, sliceFluid(owner.getFluidState(), gap, subY, sameAbove));
    }

    /**
     * The fluid code of one slice of a coarse fluid (D422): the slices follow the coarse fluid's surface where vanilla
     * draws and measures it (its own height, amount / 9, or the whole cell with the same fluid above). A slice the
     * fluid fills more than half is full: a source where the coarse cell is one, else falling (flowing fluid never
     * makes sources across a seam, P5, D70), so it feeds the finer cells beside it as the body of water it is part of.
     * A slice it fills half or less is the film it is: flowing with the amount whose own height ends exactly at the
     * coarse surface (a normal source's top 1/8 slice is 1/9 full: amount 1), too thin to feed anything. Slices above
     * the surface are empty.
     */
    public static int sliceFluid(net.minecraft.world.level.material.FluidState fluid, int gap, int subY, boolean sameAbove) {
        if (fluid.isEmpty()) return 0;
        if (!(fluid.getType() instanceof net.minecraft.world.level.material.FlowingFluid ff)) return MarkerProps.encode(fluid);
        int fill = sliceFill(fluid.getAmount(), sameAbove, gap, subY);
        if (fill == 0) return 0;
        if (fill == FULL) return MarkerProps.encode(fluid.isSource() ? ff.getSource(false) : ff.getFlowing(8, true));
        return MarkerProps.encode(ff.getFlowing(fill, false));
    }

    /** {@link #sliceFill}: the slice is full. */
    public static final int FULL = 9;

    /**
     * How full slice {@code subY} (of 2^gap) of a coarse fluid of this amount is (D422): 0 above the surface,
     * {@link #FULL} when the fluid fills more than half of it, else the film's amount 1..4, in ninths of the slice's own
     * height, whose own height ends exactly at the coarse surface (amount / 9 of the coarse cell, the whole cell with
     * the same fluid above it).
     */
    public static int sliceFill(int amount, boolean sameAbove, int gap, int subY) {
        int ninths = (sameAbove ? 9 : amount) * (1 << gap) - 9 * subY;
        if (ninths <= 0) return 0;
        return ninths >= 5 ? FULL : ninths;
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
