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
 *     ({@link #coverShapeChanged}, D371).</li>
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
     * are not forwarded.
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
        return at.state().shouldRedstoneWireConnectTo(at.level(), at.pos(), direction);
    }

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
        }
        return best;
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

    // ------------------------------------------------------------------ the shape port, fine to coarse (D371)

    private static int shapeDepth;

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
