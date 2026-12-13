package gulliverblocks.seam;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.Trusted;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/**
 * Redstone at the seams, beyond the signal values {@link Seams} answers
 * (DESIGN.md 6.4; play-test 6, D330–D336, docs/status/R6-redstone.md):
 * <ul>
 * <li>power through a block of another scale reaches what is behind it
 *     ({@link #centerUpdated}, D330): a source that tells the neighbours of
 *     the block it powers reaches the neighbours of the real block that
 *     marker stands for;</li>
 * <li>dust connects to a marker only where the touching face offers a
 *     connection ({@link #wireConnects}, D332);</li>
 * <li>dust feeds dust across a seam, one step of decay charged by the
 *     receiving wire ({@link #wireAcross}, D333);</li>
 * <li>comparators read containers across seams on the face they touch and
 *     keep their redstone input otherwise ({@link #comparatorInput}, D334),
 *     and hear containers change on both sides ({@link #outputChanged}, D335);</li>
 * <li>a diode's side inputs (repeater locks, comparator side inputs) read
 *     the real blocks of another scale beside it ({@link #sideInput}, D370);</li>
 * <li>shape updates reach the owner of a cover, so a normal observer, repeater
 *     or dust sees a change of another scale on its face at once
 *     ({@link #coverShapeChanged}, D371);</li>
 * <li>a source's reach counts in its own scale: a finer source powers only its
 *     own cell of a coarser block, and a consumer reading the coarser block sees
 *     that power only where the cell touches it ({@link #signalOf}, D427, D428).</li>
 * </ul>
 * Everything is answered from the cells themselves, in each lattice's own units.
 */
public final class SeamRedstone {
    private SeamRedstone() {}

    private static boolean marker(BlockState state) {
        return state.getBlock() instanceof LatticeMarkerBlock;
    }

    private static boolean split(BlockState state) {
        return state.getBlock() instanceof LatticeMarkerBlock m && m.isSplit();
    }

    /** The real block a covered cell belongs to, with its own cell. */
    private record Owner(Cell cell, LatticeWorld.At at) {
    }

    private static @Nullable Owner owner(LatticeWorld w, Cell cell) {
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() != LatticeOctree.Kind.COVERED || info.state().isAir() || marker(info.state())) return null;
        LatticeWorld.At at = w.at(info.owner());
        if (at == null) return null;
        return new Owner(info.owner(), new LatticeWorld.At(at.level(), at.pos(), info.state()));
    }

    /** How far up its owner's cell a covered cell sits, in its own cells (0: the owner's bottom layer). */
    private static int subY(Cell cell, Cell owner) {
        return cell.y() - (owner.y() << (owner.k() - cell.k()));
    }

    /**
     * The owned, non-air real cells of split cell {@code top} that touch its neighbour at
     * {@code top + toward}, through nested splits, with their cells.
     */
    static void face(LatticeWorld w, Cell top, Direction toward, BiConsumer<Cell, LatticeWorld.At> out) {
        faceOf(w, top, toward, out);
    }

    private static void faceOf(LatticeWorld w, Cell cell, Direction toward, BiConsumer<Cell, LatticeWorld.At> out) {
        if (cell.k() - 1 < w.minLattice()) return;
        int axis = toward.getAxis().ordinal();
        int bit = toward.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        for (int i = 0; i < 8; i++) {
            if (((i >> axis) & 1) != bit) continue;
            Cell c = cell.child(i);
            LatticeWorld.At at = w.at(c);
            if (at == null || at.state().isAir()) continue;
            if (split(at.state())) faceOf(w, c, toward, out);
            else out.accept(c, at);
        }
    }

    /** Whether a cell inside split cell {@code top} lies in its bottom layer (the floor dust lies on). */
    private static boolean bottom(Cell top, Cell c) {
        return c.y() - (top.y() << (top.k() - c.k())) == 0;
    }

    // ------------------------------------------------------------------ power through a block (D330, D331)

    /**
     * A block asked for the neighbours of {@code pos} to be told (vanilla's updateNeighborsAt: a lever,
     * torch, repeater or dust telling what is behind the block it powers). Where {@code pos} is a marker,
     * the block physically there is the owner of a cover or the content of a split cell: its neighbours are
     * told too, in their own lattice. A cover forwards to its owner; a split cell to the conductors on the
     * face that touches the source (D331). Structural updates (a marker's own write, aggregate refreshes)
     * are not forwarded. A cover's owner tells all six of its neighbours even though a finer source powers
     * only its own cell of the owner (D427): each neighbour reads what reaches it, and one told for nothing
     * finds no power.
     */
    public static void centerUpdated(Level level, BlockPos pos, Block source, @Nullable Direction skip) {
        if (level.isClientSide() || source instanceof LatticeMarkerBlock || !(level instanceof ServerLevel sl)) return;
        BlockState state = sl.getBlockState(pos);
        if (!(state.getBlock() instanceof LatticeMarkerBlock m)) return;
        if (Trusted.isWriting(level, pos)) return;
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return;
        try {
            LatticeWorld w = s.world();
            if (!m.isSplit()) {
                Owner o = owner(w, s.cell());
                if (o != null) o.at().level().updateNeighborsAt(o.at().pos(), source);
                return;
            }
            for (Direction d : sourceFaces(sl, pos, source, skip)) {
                face(w, s.cell(), d, (c, at) -> {
                    if (at.state().isRedstoneConductor(at.level(), at.pos())) at.level().updateNeighborsAt(at.pos(), source);
                });
            }
        } finally {
            Seams.leave();
        }
    }

    /**
     * The faces of a split cell a source sits on, by side bits (D331, D373), remembered per split cell so a
     * source that has just gone is still found where it was.
     */
    private static final Map<Level, Long2ByteOpenHashMap> SOURCE_SIDES = new WeakHashMap<>();

    /**
     * The faces of a split cell a source may sit on: the diode's own side where vanilla names it, else
     * every side with a signal source now, plus the sides that held one when this cell was last told and
     * hold none now (a source just removed, D373); with neither (nothing remembered, e.g. after a restart),
     * the sides holding air or a block of the source's kind; failing that all six.
     */
    private static EnumSet<Direction> sourceFaces(ServerLevel level, BlockPos pos, Block source, @Nullable Direction skip) {
        EnumSet<Direction> faces = EnumSet.noneOf(Direction.class);
        if (skip != null) {
            faces.add(skip);
            return faces;
        }
        BlockState[] around = new BlockState[6];
        int now = 0;
        for (Direction d : Direction.values()) {
            BlockState n = level.getBlockState(pos.relative(d));
            around[d.ordinal()] = n;
            if (!marker(n) && n.isSignalSource()) now |= 1 << d.ordinal();
        }
        Long2ByteOpenHashMap memo = SOURCE_SIDES.computeIfAbsent(level, l -> new Long2ByteOpenHashMap());
        int gone = memo.get(pos.asLong()) & ~now;
        if (now != 0) {
            if (memo.size() > 4096) memo.clear();
            memo.put(pos.asLong(), (byte) now);
        } else {
            memo.remove(pos.asLong());
        }
        int sides = now | gone;
        if (sides != 0) {
            for (Direction d : Direction.values()) if ((sides >> d.ordinal() & 1) != 0) faces.add(d);
            return faces;
        }
        for (Direction d : Direction.values()) {
            BlockState n = around[d.ordinal()];
            if (n.isAir() || n.is(source)) faces.add(d);
        }
        return faces.isEmpty() ? EnumSet.allOf(Direction.class) : faces;
    }

    /**
     * Experimental redstone (feature flag): its wire evaluator tells a wire's neighbours with direct
     * neighborChanged calls, which skip the D330 hook. A wire whose power changed tells, for every marker it
     * touches (below it, or beside it where it connects), the real blocks on that marker's face, as the
     * default evaluator's updateNeighborsAt does (D374).
     */
    public static void wireUpdated(Level level, BlockPos wire) {
        if (level.isClientSide()) return;
        BlockState state = level.getBlockState(wire);
        if (!(state.getBlock() instanceof RedstoneWireBlock)) return;
        for (Direction d : Direction.values()) {
            if (d == Direction.UP) continue;
            if (d != Direction.DOWN && !state.getValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(d)).isConnected()) continue;
            BlockPos n = wire.relative(d);
            if (marker(level.getBlockState(n))) centerUpdated(level, n, state.getBlock(), d.getOpposite());
        }
    }

    // ------------------------------------------------------------------ a source's reach in its own scale (D427, D428)

    /**
     * The conductors whose power is being collected on this thread (vanilla's getSignal of a conductor, then its
     * getDirectSignalTo), innermost last: level, position, the direction from the asker to the conductor and, for a
     * finer asker reading one of the conductor's covers, that cover's cell.
     */
    private static final class Reads {
        final Object[] level = new Object[64];
        final long[] pos = new long[64];
        final Direction[] dir = new Direction[64];
        final Cell[] region = new Cell[64];
        int depth;
    }

    private static final ThreadLocal<Reads> READS = ThreadLocal.withInitial(Reads::new);

    /**
     * Vanilla's getSignal of the block at {@code pos} asked from {@code pos - direction} (SignalGetter's default,
     * which the levels run through here: mixin/MixinServerLevelSignalR12R): the block's own signal, and for a
     * conductor the strong power into it, as {@link #conductorPower} counts it. {@code region}: the asker touches only
     * that cell of the block (a finer asker reading one of its covers); null, its whole face.
     */
    public static int signalOf(Level level, BlockPos pos, Direction direction, @Nullable Cell region) {
        BlockState state = level.getBlockState(pos);
        int signal = state.getSignal(level, pos, direction);
        return weakPowered(state, level, pos, direction) ? Math.max(signal, conductorPower(level, pos, direction, region)) : signal;
    }

    /** Whether vanilla's getSignal adds the strong power into this block: a conductor (NeoForge asks its own hook). */
    public static boolean weakPowered(BlockState state, Level level, BlockPos pos, Direction direction) {
        //#if NEOFORGE || FORGE
        return state.shouldCheckWeakPower(level, pos, direction);
        //#else
        //$$ return state.isRedstoneConductor(level, pos);
        //#endif
    }

    /**
     * The strong power into the conductor at {@code pos} (vanilla's getDirectSignalTo) as the block asking from
     * {@code pos - direction} sees it: while it runs, a split cell beside the conductor counts only the finer sources
     * whose powered cell touches the asker (D427, {@link #reachSignal}).
     */
    private static int conductorPower(Level level, BlockPos pos, Direction direction, @Nullable Cell region) {
        Reads r = READS.get();
        int d = r.depth;
        if (d >= r.pos.length) return level.getDirectSignalTo(pos);
        r.level[d] = level;
        r.pos[d] = pos.asLong();
        r.dir[d] = direction;
        r.region[d] = region;
        r.depth = d + 1;
        try {
            return level.getDirectSignalTo(pos);
        } finally {
            r.depth = d;
            r.level[d] = null;
            r.region[d] = null;
        }
    }

    /**
     * The strong signal of split cell {@code cell} (at {@code pos}) into the conductor at {@code pos - direction}
     * while vanilla collects that conductor's power for an asker it knows ({@link #conductorPower}), or -1 when it
     * doesn't (the whole face counts, as before). A finer source on the face powers one cell of its own scale, the
     * one behind it (vanilla's getDirectSignal toward it): it counts only when that cell lies on the conductor's face
     * toward the asker and, for a finer asker reading one cover, overlaps that cover (D427).
     */
    static int reachSignal(BlockGetter level, BlockPos pos, LatticeWorld w, Cell cell, Direction direction) {
        Reads r = READS.get();
        int d = r.depth - 1;
        if (d < 0 || r.level[d] != level) return -1;
        int sx = direction.getStepX(), sy = direction.getStepY(), sz = direction.getStepZ();
        if (r.pos[d] != BlockPos.asLong(pos.getX() - sx, pos.getY() - sy, pos.getZ() - sz)) return -1;
        Direction toward = r.dir[d].getOpposite();
        Cell region = r.region[d];
        Cell conductor = new Cell(cell.k(), cell.x() - sx, cell.y() - sy, cell.z() - sz);
        int[] best = {0};
        face(w, cell, direction.getOpposite(), (c, at) -> {
            if (best[0] >= 15) return;
            int v = at.level().getDirectSignal(at.pos(), direction);
            if (v > best[0] && touches(conductor, new Cell(c.k(), c.x() - sx, c.y() - sy, c.z() - sz), toward, region)) best[0] = v;
        });
        return best[0];
    }

    /**
     * Whether {@code powered}, a finer cell of {@code conductor}, lies on the conductor's face {@code toward} and,
     * where {@code region} (another cell of the conductor, on that face) is given, overlaps it.
     */
    static boolean touches(Cell conductor, Cell powered, Direction toward, @Nullable Cell region) {
        int gap = conductor.k() - powered.k();
        if (gap <= 0) return true;
        int cc = switch (toward.getAxis()) {
            case X -> conductor.x();
            case Y -> conductor.y();
            case Z -> conductor.z();
        };
        int pc = switch (toward.getAxis()) {
            case X -> powered.x();
            case Y -> powered.y();
            case Z -> powered.z();
        };
        int edge = toward.getAxisDirection() == Direction.AxisDirection.POSITIVE ? ((cc + 1) << gap) - 1 : cc << gap;
        if (pc != edge) return false;
        if (region == null) return true;
        return region.k() >= powered.k() ? powered.ancestor(region.k()).equals(region) : region.ancestor(powered.k()).equals(powered);
    }

    // ------------------------------------------------------------------ dust connections (D332)

    /**
     * Whether dust beside a marker connects to it ({@code direction}: from the dust to the marker). Only
     * where the touching face offers a connection: a signal source there that connects that way by its own
     * rule, or dust lying on the same floor (the bottom layer of the cell). No step-up/down connections
     * across scales ({@code direction} null).
     */
    public static boolean wireConnects(boolean split, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        if (direction == null) return false;
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return false;
        try {
            LatticeWorld w = s.world();
            if (split) {
                boolean[] yes = {false};
                face(w, s.cell(), direction.getOpposite(), (c, at) -> {
                    if (!yes[0]) yes[0] = offers(at, direction, bottom(s.cell(), c));
                });
                return yes[0];
            }
            Owner o = owner(w, s.cell());
            return o != null && offers(o.at(), direction, subY(s.cell(), o.cell()) == 0);
        } finally {
            Seams.leave();
        }
    }

    private static boolean offers(LatticeWorld.At at, Direction direction, boolean sameFloor) {
        if (at.state().getBlock() instanceof RedstoneWireBlock) return sameFloor;
        //#if MC >= 26.3 && !FORGE
        return at.state().shouldRedstoneWireConnectTo(at.level(), at.pos(), direction);
        //#elif NEOFORGE || FORGE
        //$$ return at.state().canRedstoneConnectTo(at.level(), at.pos(), direction);
        //#else
        //$$ return wireConnectsVanilla(at.state(), direction);
        //#endif
    }

    //#if MC < 26.3 && FABRIC
    //$$ /** Vanilla's {@code RedStoneWireBlock.shouldConnectTo(BlockState, Direction)} before 26.3 (protected there), markers by their face (D409). */
    //$$ public static boolean wireConnectsVanilla(BlockState state, @Nullable Direction direction) {
    //$$     if (state.is(Blocks.REDSTONE_WIRE)) return true;
    //$$     if (state.is(Blocks.REPEATER)) {
    //$$         Direction facing = state.getValue(net.minecraft.world.level.block.RepeaterBlock.FACING);
    //$$         return facing == direction || facing.getOpposite() == direction;
    //$$     }
    //$$     if (state.is(Blocks.OBSERVER)) return direction == state.getValue(net.minecraft.world.level.block.ObserverBlock.FACING);
    //$$     return state.isSignalSource() && direction != null;
    //$$ }
    //#endif

    // ------------------------------------------------------------------ dust to dust (D333)

    /**
     * The strongest dust across a seam from the dust at {@code pos}, on its four sides: dust of another
     * scale lying on the same floor and touching it. The caller charges one step of decay, as for any
     * dust neighbour (vanilla's getIncomingWireSignal).
     */
    public static int wireAcross(Level level, BlockPos pos) {
        if (level.isClientSide()) return 0;
        int best = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = pos.relative(d);
            BlockState ns = level.getBlockState(n);
            if (marker(ns)) best = Math.max(best, wirePower(level, n, split(ns), d));
            // the diagonal wires vanilla reads (step up over a conductor, step down past a non-conductor), D381
            BlockPos up = n.above(), down = n.below();
            BlockState us = level.getBlockState(up), ds = level.getBlockState(down);
            if (!marker(us) && !marker(ds)) continue;
            if (conductor(level, n, ns)) {
                BlockPos above = pos.above();
                if (marker(us) && !conductor(level, above, level.getBlockState(above))) best = Math.max(best, stepDust(level, up, split(us), d, true));
            } else if (marker(ds)) {
                best = Math.max(best, stepDust(level, down, split(ds), d, false));
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ step connections (D381)

    /** Whether the block at {@code pos} conducts redstone, a cover answering for its owner (markers themselves never do). */
    private static boolean conductor(BlockGetter level, BlockPos pos, BlockState st) {
        if (!marker(st)) return st.isRedstoneConductor(level, pos);
        if (split(st)) return false;
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return false;
        try {
            Owner o = owner(s.world(), s.cell());
            return o != null && o.at().state().isRedstoneConductor(o.at().level(), o.at().pos());
        } finally {
            Seams.leave();
        }
    }

    /** Whether a cell inside split cell {@code top} lies in its top layer. */
    private static boolean topLayer(Cell top, Cell c) {
        int gap = top.k() - c.k();
        return c.y() - (top.y() << gap) == (1 << gap) - 1;
    }

    /**
     * The power of dust of another scale at marker {@code p} that dust stepping toward {@code d} meets there
     * (-1: none). Step up ({@code up}, p above the block beside the asker): dust lying on that block — a split
     * cell's dust in its bottom layer, a cover in the bottom layer of a dust owner. Step down (p below the cell
     * beside the asker): dust one of its own blocks below the asker's floor, climbing to it — a split cell's dust
     * in its top layer, a cover in the top layer of a dust owner. Always on the face toward the asker.
     */
    private static int stepDust(BlockGetter level, BlockPos p, boolean split, Direction d, boolean up) {
        Seams.Site s = Seams.site(level, p);
        if (s == null || !Seams.enter()) return -1;
        try {
            LatticeWorld w = s.world();
            Direction back = d.getOpposite();
            if (split) {
                int[] best = {-1};
                face(w, s.cell(), back, (c, at) -> {
                    if (at.state().getBlock() instanceof RedstoneWireBlock && (up ? bottom(s.cell(), c) : topLayer(s.cell(), c))) {
                        best[0] = Math.max(best[0], at.state().getValue(RedstoneWireBlock.POWER));
                    }
                });
                return best[0];
            }
            Cell c = s.cell();
            Owner o = owner(w, c);
            if (o == null || !(o.at().state().getBlock() instanceof RedstoneWireBlock)) return -1;
            if (subY(c, o.cell()) != (up ? 0 : (1 << (o.cell().k() - c.k())) - 1)) return -1;
            Cell n = new Cell(c.k(), c.x() + back.getStepX(), c.y(), c.z() + back.getStepZ());
            if (n.ancestor(o.cell().k()).equals(o.cell())) return -1;
            return o.at().state().getValue(RedstoneWireBlock.POWER);
        } finally {
            Seams.leave();
        }
    }

    /**
     * Vanilla's getConnectingSide for dust at {@code pos} toward {@code d} answered {@code vanilla}; step
     * connections to dust of another scale are added by vanilla's own rules (D381): up onto dust lying on the
     * placeable block beside it (UP where that block's side is sturdy, else SIDE) when nothing conducting is above
     * the asker, down to dust climbing to it past a non-conducting neighbour (SIDE). Conductors are the real blocks
     * (a cover answers for its owner).
     */
    public static RedstoneSide stepSide(BlockGetter level, BlockPos pos, Direction d, RedstoneSide vanilla) {
        if (vanilla == RedstoneSide.UP) return vanilla;
        BlockPos rel = pos.relative(d), up = rel.above(), down = rel.below();
        BlockState us = level.getBlockState(up), ds = level.getBlockState(down);
        boolean mu = marker(us), md = marker(ds);
        if (!mu && !md) return vanilla;
        if (Seams.site(level, pos) == null) return vanilla;
        BlockState rs = level.getBlockState(rel);
        if (mu) {
            BlockPos above = pos.above();
            boolean placeable = rs.getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock
                    || rs.isFaceSturdy(level, rel, Direction.UP) || rs.is(Blocks.HOPPER);
            if (placeable && !conductor(level, above, level.getBlockState(above)) && stepDust(level, up, split(us), d, true) >= 0) {
                return rs.isFaceSturdy(level, rel, d.getOpposite()) ? RedstoneSide.UP : RedstoneSide.SIDE;
            }
        }
        if (vanilla == RedstoneSide.NONE && md && !conductor(level, rel, rs) && stepDust(level, down, split(ds), d, false) >= 0) {
            return RedstoneSide.SIDE;
        }
        return vanilla;
    }

    /**
     * Vanilla's updateIndirectNeighbourShapes for dust at {@code pos} (placed, changed or removed): it reshapes the
     * wires diagonal to it; where a diagonal is a marker, the dust of another scale there that steps to this one
     * reshapes toward it (D381).
     */
    public static void wireStepNeighbours(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel) || shapeDepth > 2) return;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (state.getValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(d)) == RedstoneSide.NONE) continue;
            BlockPos n = pos.relative(d);
            if (level.getBlockState(n).getBlock() instanceof RedstoneWireBlock) continue;
            for (BlockPos p : new BlockPos[]{n.above(), n.below()}) {
                BlockState ps = level.getBlockState(p);
                if (marker(ps)) reshapeStep(level, p, split(ps), d, p.getY() > n.getY());
            }
        }
    }

    private static void reshapeStep(BlockGetter level, BlockPos p, boolean split, Direction d, boolean up) {
        Seams.Site s = Seams.site(level, p);
        if (s == null || !Seams.enter()) return;
        try {
            LatticeWorld w = s.world();
            Direction back = d.getOpposite();
            if (split) {
                face(w, s.cell(), back, (c, at) -> {
                    if (at.state().getBlock() instanceof RedstoneWireBlock && (up ? bottom(s.cell(), c) : topLayer(s.cell(), c))) {
                        reshape(at.level(), at.pos(), back);
                    }
                });
                return;
            }
            if (stepDust(level, p, false, d, up) >= 0) {
                Owner o = owner(w, s.cell());
                if (o != null) reshape(o.at().level(), o.at().pos(), back);
            }
        } finally {
            Seams.leave();
        }
    }

    /** Vanilla's shape update of a wire from its side {@code toward}, as a diagonal wire gets it. */
    private static void reshape(ServerLevel l, BlockPos p, Direction toward) {
        BlockState st = l.getBlockState(p);
        if (!(st.getBlock() instanceof RedstoneWireBlock)) return;
        shapeDepth++;
        try {
            BlockPos np = p.relative(toward);
            BlockState updated = st.updateShape(l, l, p, toward, np, l.getBlockState(np), l.getRandom());
            if (updated != st) Block.updateOrDestroy(st, updated, l, p, Block.UPDATE_ALL);
        } finally {
            shapeDepth--;
        }
    }

    private static int wirePower(Level level, BlockPos pos, boolean split, Direction direction) {
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return 0;
        try {
            LatticeWorld w = s.world();
            if (split) {
                int[] best = {0};
                face(w, s.cell(), direction.getOpposite(), (c, at) -> {
                    if (bottom(s.cell(), c) && at.state().getBlock() instanceof RedstoneWireBlock) {
                        best[0] = Math.max(best[0], at.state().getValue(RedstoneWireBlock.POWER));
                    }
                });
                return best[0];
            }
            Owner o = owner(w, s.cell());
            if (o == null || !(o.at().state().getBlock() instanceof RedstoneWireBlock) || subY(s.cell(), o.cell()) != 0) return 0;
            return o.at().state().getValue(RedstoneWireBlock.POWER);
        } finally {
            Seams.leave();
        }
    }

    // ------------------------------------------------------------------ comparators (D334, D335)

    /**
     * What a comparator facing a marker reads ({@code facing}: from the comparator to the marker), or -1
     * where nothing on the touching face has an analog output (the comparator keeps its redstone input).
     * A cover answers its owner's analog output. A split cell answers the strongest cell on the face: a
     * container's analog output, any other cell's redstone signal toward the comparator.
     */
    public static int comparatorInput(Level level, BlockPos pos, Direction facing) {
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return -1;
        try {
            LatticeWorld w = s.world();
            Direction back = facing.getOpposite();
            BlockState st = level.getBlockState(pos);
            if (!split(st)) {
                Owner o = owner(w, s.cell());
                if (o == null || !o.at().state().hasAnalogOutputSignal()) return -1;
                return o.at().state().getAnalogOutputSignal(o.at().level(), o.at().pos(), back);
            }
            boolean[] analog = {false};
            int[] best = {0};
            face(w, s.cell(), back, (c, at) -> {
                int v;
                if (at.state().hasAnalogOutputSignal()) {
                    analog[0] = true;
                    v = at.state().getAnalogOutputSignal(at.level(), at.pos(), back);
                } else {
                    v = at.level().getSignal(at.pos(), facing);
                    if (at.state().is(Blocks.REDSTONE_WIRE)) v = Math.max(v, at.state().getValue(RedstoneWireBlock.POWER));
                }
                best[0] = Math.max(best[0], v);
            });
            return analog[0] ? best[0] : -1;
        } finally {
            Seams.leave();
        }
    }

    /**
     * A block with an analog output changed at {@code pos} (vanilla's updateNeighbourForOutputSignal, which
     * only reaches comparators and conductors of its own lattice): comparators of other lattices that read
     * it, directly or through one conductor, are told too.
     */
    public static void outputChanged(Level level, BlockPos pos, Block block) {
        if (level.isClientSide() || !(level instanceof ServerLevel)) return;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = pos.relative(d);
            if (!level.hasChunkAt(n)) continue;
            BlockState ns = level.getBlockState(n);
            if (marker(ns)) {
                comparatorsBehind(level, n, split(ns), d, block, true);
            } else if (ns.isRedstoneConductor(level, n)) {
                BlockPos n2 = n.relative(d);
                if (!level.hasChunkAt(n2)) continue;
                BlockState s2 = level.getBlockState(n2);
                if (marker(s2)) comparatorsBehind(level, n2, split(s2), d, block, false);
            }
        }
    }

    private static void comparatorsBehind(Level level, BlockPos pos, boolean split, Direction d, Block block, boolean throughConductor) {
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return;
        try {
            LatticeWorld w = s.world();
            if (split) {
                face(w, s.cell(), d.getOpposite(), (c, at) -> tell(at.level(), at.pos(), at.state(), d, block, throughConductor));
                return;
            }
            Owner o = owner(w, s.cell());
            if (o != null) tell(o.at().level(), o.at().pos(), o.at().state(), d, block, throughConductor);
        } finally {
            Seams.leave();
        }
    }

    private static void tell(ServerLevel level, BlockPos pos, BlockState state, Direction d, Block block, boolean throughConductor) {
        if (state.is(Blocks.COMPARATOR)) {
            level.neighborChanged(state, pos, block, null, false);
        } else if (throughConductor && state.isRedstoneConductor(level, pos)) {
            BlockPos p = pos.relative(d);
            BlockState c = level.getBlockState(p);
            if (c.is(Blocks.COMPARATOR)) level.neighborChanged(c, p, block, null, false);
        }
    }

    // ------------------------------------------------------------------ diode side inputs (D370)

    /**
     * A diode's side inputs across a seam (vanilla's getControlInputSignal, which sees a marker as no
     * diode and no redstone block): the strongest of its two sides that are markers, read from the real
     * blocks touching it there. Repeaters ({@code onlyDiodes}) are locked by a diode of another scale whose
     * output faces them; comparators take a redstone block as 15, dust as its power, any other source by its
     * direct signal. Diodes and dust are floor layers: they count only on the same floor as the asker (the
     * bottom layer of a split cell, a cover at the bottom of its owner), as in D332.
     */
    public static int sideInput(BlockGetter level, BlockPos pos, Direction facing, boolean onlyDiodes) {
        if (!(level instanceof ServerLevel)) return 0;
        int best = 0;
        for (Direction side : new Direction[]{facing.getClockWise(), facing.getCounterClockWise()}) {
            BlockPos n = pos.relative(side);
            BlockState ns = level.getBlockState(n);
            if (marker(ns)) best = Math.max(best, controlAcross(level, n, split(ns), side, onlyDiodes));
        }
        return best;
    }

    private static int controlAcross(BlockGetter level, BlockPos pos, boolean split, Direction side, boolean onlyDiodes) {
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return 0;
        try {
            LatticeWorld w = s.world();
            if (split) {
                int[] best = {0};
                face(w, s.cell(), side.getOpposite(), (c, at) -> best[0] = Math.max(best[0], control(at, side, onlyDiodes, bottom(s.cell(), c))));
                return best[0];
            }
            Owner o = owner(w, s.cell());
            return o == null ? 0 : control(o.at(), side, onlyDiodes, subY(s.cell(), o.cell()) == 0);
        } finally {
            Seams.leave();
        }
    }

    private static int control(LatticeWorld.At at, Direction side, boolean onlyDiodes, boolean sameFloor) {
        BlockState st = at.state();
        boolean diode = DiodeBlock.isDiode(st);
        if (onlyDiodes) return diode && sameFloor ? at.level().getDirectSignal(at.pos(), side) : 0;
        if (st.is(Blocks.REDSTONE_BLOCK)) return 15;
        if (st.getBlock() instanceof RedstoneWireBlock) return sameFloor ? st.getValue(RedstoneWireBlock.POWER) : 0;
        if (diode && !sameFloor) return 0;
        return st.isSignalSource() ? at.level().getDirectSignal(at.pos(), side) : 0;
    }

    // ------------------------------------------------------------------ the shape port, fine to coarse (D371, D382)

    private static int shapeDepth;

    /**
     * A finer cell was written with shape updates (not a structural write): the blocks beside each split cell
     * holding it get vanilla's updateShape toward it at once, on every side the cell doesn't touch (the face it
     * touches reached them through the covers there, D371). The end-of-tick aggregate refresh sends the same
     * update; sent now, a normal observer facing a split cell sees a change deep inside it in the same tick as a
     * change of a normal block (D382). Markers (structural) and blocks of other scales (markers) are skipped.
     */
    public static void fineChanged(LatticeWorld w, net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
        if (marker(state) || shapeDepth > 2) return;
        Seams.Site s = Seams.site(level, pos);
        if (s == null || !Seams.enter()) return;
        shapeDepth++;
        try {
            Cell c = s.cell();
            for (int j = c.k() + 1; j <= 0; j++) {
                Cell a = c.ancestor(j);
                LatticeWorld.At at = w.at(a);
                if (at == null || !split(at.state())) return;
                int gap = j - c.k(), max = (1 << gap) - 1;
                int lx = c.x() - (a.x() << gap), ly = c.y() - (a.y() << gap), lz = c.z() - (a.z() << gap);
                for (Direction d : Direction.values()) {
                    int l = d.getAxis() == Direction.Axis.X ? lx : d.getAxis() == Direction.Axis.Y ? ly : lz;
                    if (l == (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? max : 0)) continue;
                    BlockPos np = at.pos().relative(d);
                    ServerLevel nl = at.level();
                    if (j == 0 && !nl.isLoaded(np)) continue;
                    BlockState ns = nl.getBlockState(np);
                    if (ns.isAir() || marker(ns)) continue;
                    BlockState updated = ns.updateShape(nl, nl, np, d.getOpposite(), at.pos(), at.state(), nl.getRandom());
                    if (updated != ns) Block.updateOrDestroy(ns, updated, nl, np, Block.UPDATE_ALL);
                }
            }
        } finally {
            shapeDepth--;
            Seams.leave();
        }
    }

    /**
     * A cover's neighbour toward {@code toNeighbour} changed to {@code neighbour} (a block of the cover's
     * lattice, finer than the cover's owner). Where the cover lies on its owner's surface toward that change,
     * the owner gets vanilla's updateShape with what it sees there now (the split cell holding the change):
     * a normal observer facing a split cell fires in the same tick as at one scale, a normal repeater beside
     * a 1/8 repeater (re)locks, normal dust reshapes. Structural changes (a marker as the new neighbour) are
     * not forwarded; nesting is bounded with the coarse-to-fine port (family/ShapePort).
     */
    public static void coverShapeChanged(LevelReader level, BlockPos pos, Direction toNeighbour, BlockState neighbour) {
        if (marker(neighbour) || shapeDepth > 2) return;
        Seams.Site s = Seams.site(level, pos);
        if (s == null) return;
        LatticeWorld w = s.world();
        Cell c = s.cell();
        Owner o = owner(w, c);
        if (o == null) return;
        Cell n = new Cell(c.k(), c.x() + toNeighbour.getStepX(), c.y() + toNeighbour.getStepY(), c.z() + toNeighbour.getStepZ());
        if (n.ancestor(o.cell().k()).equals(o.cell())) return;
        ServerLevel ol = o.at().level();
        BlockPos op = o.at().pos();
        BlockState os = ol.getBlockState(op);
        if (os.isAir() || marker(os)) return;
        shapeDepth++;
        try {
            BlockPos np = op.relative(toNeighbour);
            BlockState updated = os.updateShape(ol, ol, op, toNeighbour, np, ol.getBlockState(np), ol.getRandom());
            if (updated != os) Block.updateOrDestroy(os, updated, ol, op, Block.UPDATE_ALL);
        } finally {
            shapeDepth--;
        }
    }
}
