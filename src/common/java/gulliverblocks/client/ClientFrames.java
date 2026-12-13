package gulliverblocks.client;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.frame.Surfaces;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.network.FrameHandshake;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.seam.Seams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The local player's Scale Frame on the client (DESIGN.md 7; R5 frames,
 * D250). A player's own movement is computed by its client and only
 * checked by the server, so "a 1/8 player moves like a vanilla player among
 * 1/8 blocks" has to be true here: the local player runs the same frame
 * regions as on the server (and its whole {@code LocalPlayer.aiStep}),
 * through the same {@link ScaleFrame} code, inside the client's level of
 * its lattice.
 *
 * What the server's lattice level answers through the octree, the client
 * level answers from what the client holds ({@link #view}): the stored
 * states of the client lattice levels and of the world, read the way
 * {@code LatticeWorld.viewOfAir} and {@code coarseView} read the octree
 * (ClientSeams does the same for marker shapes, D242). A lattice the
 * client holds nothing of yet still gets a level, empty, so the player
 * stands on the covers of world terrain there.
 *
 * Frames are only predicted when the server frames players by the same
 * rules ({@link FrameHandshake}, D252).
 */
public final class ClientFrames implements ScaleFrame.ClientHook, Surfaces.ClientSource {
    /** {@code -Dlilliput_unbound.clientFrames=false}: no prediction, the player stays unframed on both sides (D240 behaviour). */
    private static final boolean ENABLED = !"false".equals(System.getProperty("lilliput_unbound.clientFrames"));
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** The connection Hello was said on; a new connection starts over. */
    private static @Nullable Object greeted;
    /** Whether the server frames this player by our rules, and its enabled lattices. */
    private static boolean ready;
    /** Whether the server frames this player's fluid update only, by our rules (R5 fluid frames, D274, D277). */
    private static boolean fluid;
    /** Whether the server checks steered vehicles in their frames by our rules: it said Rules of our version (D380). */
    private static boolean vehicles;
    /** The player scenario's baseline: steered vehicles move unframed, as before D380. */
    public static boolean vehiclesOff;
    private static int minLattice, maxLattice;
    /** Views of coarse cells, valid for one client tick. */
    private static final Map<Cell, BlockState> COARSE = new HashMap<>();

    private ClientFrames() {}

    public static void init() {
        ClientFrames hook = new ClientFrames();
        ScaleFrame.client = hook;
        Surfaces.client = hook;
        gulliverblocks.family.Contact.client = ClientFrames::behind;
        gulliverblocks.matter.Brushing.client = new ClientBrushing();
        // after ClientSeams.init: split cells of the coarse lattices 2 and up get their shape here (D251)
        Seams.ShapeSource seams = Seams.client;
        if (seams != null) {
            Seams.client = (split, level, pos, ctx, kind) -> {
                if (split && level instanceof ClientLatticeLevel l && l.key().lattice() >= 2) {
                    return coarseSplitShape(Outlines.cell(l.transform(), pos.getX(), pos.getY(), pos.getZ()), ctx, kind);
                }
                return seams.shape(split, level, pos, ctx, kind);
            };
        }
    }

    /** Split shapes of coarse cells that don't depend on the asker, valid for one client tick. */
    private static final Map<Cell, net.minecraft.world.phys.shapes.VoxelShape[]> COARSE_SHAPES = new HashMap<>();

    /**
     * The shape of a split cell of a coarse lattice k >= 2 (Seams.splitShape):
     * the union of its children, where a child that stores air is itself the
     * view of what lies below it, down to the world's blocks. ClientSeams
     * reads stored states only, which is all a world marker or a lattice-1
     * cell needs; from lattice 2 up a child is a view cell that no client
     * level stores.
     */
    private static net.minecraft.world.phys.shapes.VoxelShape coarseSplitShape(Cell cell, net.minecraft.world.phys.shapes.CollisionContext ctx,
                                                                                Seams.Kind kind) {
        boolean cacheable = Seams.cacheable(ctx, kind);
        if (cacheable) {
            net.minecraft.world.phys.shapes.VoxelShape[] v = COARSE_SHAPES.get(cell);
            if (v != null && v[kind.ordinal()] != null) return v[kind.ordinal()];
        }
        net.minecraft.world.phys.shapes.VoxelShape out = net.minecraft.world.phys.shapes.Shapes.empty();
        for (int i = 0; i < 8; i++) {
            Cell c = cell.child(i);
            BlockState st = at(c);
            if (st.isAir()) continue;
            ClientLatticeLevel l = ClientLattices.getOrCreate(c.k(), 0, 0);
            if (l == null) continue;
            LatticeTransform t = l.transform();
            BlockPos pos = new BlockPos(c.x() - (int) t.ax(), c.y() - (int) t.ay(), c.z() - (int) t.az());
            out = Seams.addChild(out, i, kind.of(st, l, pos, ctx));
        }
        out = out.optimize();
        if (cacheable) COARSE_SHAPES.computeIfAbsent(cell, x -> new net.minecraft.world.phys.shapes.VoxelShape[Seams.Kind.values().length])[kind.ordinal()] = out;
        return out;
    }

    /** Whether the local player is framed by prediction on this connection. */
    public static boolean ready() {
        return ready;
    }

    /** Once per client tick: says Hello on a new connection, drops the tick's view cache. */
    static void tick() {
        COARSE.clear();
        COARSE_SHAPES.clear();
        Minecraft mc = Minecraft.getInstance();
        Object connection = mc.getConnection();
        if (connection == null) {
            greeted = null;
            ready = false;
            fluid = false;
            vehicles = false;
            return;
        }
        if (connection == greeted || mc.player == null || !ENABLED) return;
        if (!GBNetwork.toServer.available(FrameHandshake.Hello.ID)) return;
        greeted = connection;
        ready = false;
        fluid = false;
        vehicles = false;
        GBNetwork.toServer.send(new FrameHandshake.Hello(FrameHandshake.VERSION));
    }

    static void onRules(FrameHandshake.Rules rules) {
        boolean same = ENABLED && rules.version() == FrameHandshake.VERSION;
        ready = same && rules.mode() == FrameHandshake.MODE_FULL;
        fluid = same && rules.mode() == FrameHandshake.MODE_FLUID;
        // whatever the mode: the server runs every steered vehicle's move packets in its frame (D142)
        vehicles = same;
        minLattice = rules.minLattice();
        maxLattice = rules.maxLattice();
        if (!same) GulliverBlocks.LOGGER.info("Lilliput Unbound: the server frames players by other rules (version {}), no frame prediction",
                rules.version());
    }

    // ------------------------------------------------------------------ the hook

    @Override
    public boolean predicts(Entity e) {
        return ready && e == Minecraft.getInstance().player;
    }

    /**
     * A vehicle the local player steers, with a scale (R7 entities, D380): a boat or other non-living vehicle of a home
     * lattice (synced at pairing, D343), or a living mount whose size isn't 1. The client moves it in its frame, as the
     * server checks its move packets (D142), so the server has nothing to correct.
     */
    @Override
    public boolean predictsVehicle(Entity e) {
        if (!vehicles || vehiclesOff || !ENABLED) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || e == mc.player || e.level() != mc.level || e.getControllingPassenger() != mc.player) return false;
        return e instanceof net.minecraft.world.entity.LivingEntity ? gulliverblocks.api.Bodies.size(e) != 1.0D
                : gulliverblocks.frame.Matter.lattice(e) != 0;
    }

    @Override
    public boolean fluidOnly(Entity e) {
        return fluid && e == Minecraft.getInstance().player;
    }

    /** Whether the local player's fluid update is framed on this connection (D274). */
    public static boolean fluidReady() {
        return fluid;
    }

    @Override
    public int minLattice(Entity e) {
        return minLattice;
    }

    @Override
    public int maxLattice(Entity e) {
        return maxLattice;
    }

    @Override
    public @Nullable Level frameLevel(Entity e, int k, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        // vanilla holds the player until its world chunk is there; so does the frame
        if (e.level() != mc.level || k == 0) return null;
        int tileX = k < 0 ? (int) Math.floor(x) >> LatticeTransform.TILE_BITS : 0;
        int tileZ = k < 0 ? (int) Math.floor(z) >> LatticeTransform.TILE_BITS : 0;
        return ClientLattices.getOrCreate(k, tileX, tileZ);
    }

    // ------------------------------------------------------------------ the view (DESIGN.md 5.2)

    /** The state stored at an absolute cell on the client: the world for lattice 0, else the client level holding it; air where nothing is. */
    static BlockState stored(Cell c) {
        if (c.k() == 0) {
            ClientLevel world = Minecraft.getInstance().level;
            return world == null ? AIR : world.getBlockState(new BlockPos(c.x(), c.y(), c.z()));
        }
        LatticeTargeting.Where w = LatticeTargeting.where(c);
        if (w == null) return AIR;
        return w.level() instanceof ClientLatticeLevel l ? l.storedState(w.pos()) : w.state();
    }

    private static boolean real(BlockState st) {
        return !st.isAir() && !LatticeMarkerBlock.is(st);
    }

    private static boolean split(BlockState st) {
        return st.getBlock() == GBBlocks.SPLIT;
    }

    /**
     * What vanilla code reads at a position of a client lattice level while
     * the local player is framed there: the stored state, and where air is
     * stored the view, as {@code LatticeLevel.viewState} answers it.
     */
    static BlockState view(ClientLatticeLevel l, BlockPos pos) {
        int k = l.key().lattice();
        BlockState st;
        Cell cell = null;
        if (k < 0 && !Outlines.inTile(pos.getX(), pos.getZ())) {
            // beyond the tile's edge the neighbouring tile owns the cell (the server's seam band, D34)
            cell = Outlines.cell(l.transform(), pos.getX(), pos.getY(), pos.getZ());
            st = stored(cell);
        } else {
            st = l.storedState(pos);
        }
        if (!st.isAir()) return st;
        if (pos.getY() < l.getMinY() || pos.getY() > l.getMaxY()) return st;
        if (cell == null) cell = Outlines.cell(l.transform(), pos.getX(), pos.getY(), pos.getZ());
        return k < 0 ? fineView(cell) : coarseView(cell);
    }

    /**
     * Stored air in a fine lattice (LatticeWorld.viewOfAir): the slice of
     * the block that covers the cell (a big block of a coarse lattice, a
     * world block, a block of a coarser fine lattice below a chain of
     * splits), or real air when the cell is owned or covered by air.
     */
    static BlockState fineView(Cell c) {
        for (int j = ClientLattices.maxLattice(); j >= 1; j--) {
            Cell a = c.ancestor(j);
            BlockState st = stored(a);
            if (st.isAir()) continue;
            return LatticeMarkerBlock.is(st) ? AIR : slice(st, a, c);
        }
        for (int j = 0; j > c.k(); j--) {
            Cell a = c.ancestor(j);
            BlockState st = stored(a);
            if (split(st)) continue;
            return real(st) ? slice(st, a, c) : AIR;
        }
        return AIR;
    }

    private static BlockState slice(BlockState owner, Cell a, Cell c) {
        int gap = a.k() - c.k();
        // the owner's fluid fills its cell when the same fluid is above it (LatticeWorld.sameFluidAbove, D422)
        boolean sameAbove = !owner.getFluidState().isEmpty()
                && owner.getFluidState().getType().isSame(gulliverblocks.lattice.LatticeWorld.fluidAbove(at(new Cell(a.k(), a.x(), a.y() + 1, a.z()))));
        return Seams.sliceProps(owner, gap, c.y() - (a.y() << gap), sameAbove).apply(GBBlocks.cover());
    }

    /** A coarse cell as the octree's users see it (LatticeWorld.at): the stored block, else the view. */
    private static BlockState at(Cell c) {
        BlockState st = stored(c);
        return c.k() > 0 && st.isAir() ? coarseView(c) : st;
    }

    /**
     * Stored air in a coarse lattice (LatticeWorld.coarseView): the slice
     * of a coarser big block covering it, else a split cell presenting the
     * aggregate of the finer content inside, or air when that is all air.
     */
    static BlockState coarseView(Cell c) {
        BlockState cached = COARSE.get(c);
        if (cached != null) return cached;
        BlockState view = null;
        for (int j = ClientLattices.maxLattice(); j > c.k(); j--) {
            Cell a = c.ancestor(j);
            BlockState st = stored(a);
            if (st.isAir()) continue;
            view = slice(st, a, c);
            break;
        }
        if (view == null) {
            BlockState[] children = new BlockState[8];
            boolean empty = true;
            for (int i = 0; i < 8; i++) {
                children[i] = at(c.child(i));
                if (!children[i].isAir()) empty = false;
            }
            view = empty ? AIR : Seams.aggregate(children).apply(GBBlocks.split());
        }
        COARSE.put(c, view);
        return view;
    }

    // ------------------------------------------------------------------ surfaces through markers (D45, D255)

    @Override
    public @Nullable BlockState surface(Level level, BlockPos pos, BlockState marker) {
        Cell c = ClientSeams.cellOf(level, pos);
        return c == null ? null : resolve(c, 6);
    }

    /** The cell of the real block that covers a cell (LatticeWorld.ownerOf), or null. */
    private static @Nullable Cell ownerCell(Cell c) {
        for (int j = ClientLattices.maxLattice(); j >= Math.max(c.k() + 1, 1); j--) {
            BlockState st = stored(c.ancestor(j));
            if (st.isAir()) continue;
            return real(st) ? c.ancestor(j) : null;
        }
        for (int j = 0; j > c.k(); j--) {
            BlockState st = stored(c.ancestor(j));
            if (split(st)) continue;
            return real(st) ? c.ancestor(j) : null;
        }
        return null;
    }

    /** The real block that covers a cell (LatticeWorld.ownerOf), or null. */
    private static @Nullable BlockState owner(Cell c) {
        Cell o = ownerCell(c);
        return o == null ? null : stored(o);
    }

    // ------------------------------------------------------------------ contacts through markers (D531)

    /** Contact.behind on client data: the block a cover slices, or the finer blocks of a split cell that the world box touches. */
    private static java.util.List<gulliverblocks.family.Contact.Hit> behind(Level level, BlockPos pos, net.minecraft.world.phys.AABB box) {
        Cell c = ClientSeams.cellOf(level, pos);
        if (c == null) return java.util.List.of();
        java.util.List<gulliverblocks.family.Contact.Hit> out = new java.util.ArrayList<>(2);
        Cell owner = ownerCell(c);
        if (owner != null) touch(owner, out);
        else for (int i = 0; i < 8; i++) collect(c.child(i), box, out, 0);
        return out;
    }

    private static void collect(Cell c, net.minecraft.world.phys.AABB box, java.util.List<gulliverblocks.family.Contact.Hit> out, int depth) {
        double s = Math.scalb(1.0D, c.k());
        if (c.k() < ClientLattices.minLattice()
                || !box.intersects(c.x() * s, c.y() * s, c.z() * s, (c.x() + 1) * s, (c.y() + 1) * s, (c.z() + 1) * s)) return;
        BlockState st = at(c);
        if (real(st)) touch(c, out);
        else if (split(st) && depth < 8) for (int i = 0; i < 8; i++) collect(c.child(i), box, out, depth + 1);
    }

    private static void touch(Cell c, java.util.List<gulliverblocks.family.Contact.Hit> out) {
        LatticeTargeting.Where w = LatticeTargeting.where(c);
        if (w != null) out.add(new gulliverblocks.family.Contact.Hit(w.level(), w.pos(), stored(c), c.k()));
    }

    /** Surfaces.resolve on client data: a cover is its owner, a split cell the majority of its non-air children. */
    private static @Nullable BlockState resolve(Cell c, int depth) {
        BlockState owner = owner(c);
        if (owner != null) return owner;
        if (depth == 0 || c.k() <= ClientLattices.minLattice()) return null;
        BlockState[] seen = new BlockState[8];
        int[] count = new int[8];
        int n = 0;
        for (int i = 0; i < 8; i++) {
            Cell ch = c.child(i);
            BlockState st = at(ch);
            if (LatticeMarkerBlock.is(st)) st = resolve(ch, depth - 1);
            if (st == null || st.isAir()) continue;
            int j = 0;
            while (j < n && seen[j] != st) j++;
            if (j == n) seen[n++] = st;
            count[j]++;
        }
        int best = -1;
        for (int j = 0; j < n; j++) if (best < 0 || count[j] > count[best]) best = j;
        return best < 0 ? null : seen[best];
    }
}
