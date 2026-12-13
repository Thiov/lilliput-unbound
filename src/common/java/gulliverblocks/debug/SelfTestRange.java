package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeGeometry;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeLevels;
import gulliverblocks.lattice.LatticePages;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * R4 range self-test (area index 9): the ends of the lattice range that the
 * default runs never touch. Active only when the config enables them
 * (scripts/selftest.sh with GB_SELFTEST_MAX_LATTICE=4 or 5 and/or
 * GB_SELFTEST_MIN_LATTICE=-4 or -5).
 *
 * Coarse end (16x, 32x): geometry of the Overworld and Nether lattices 4
 * and 5, their levels, {@code /lilliput_unbound place} at 4 and 5 across the
 * restart, one block of each size (covers over its whole world volume,
 * collision and outline through the covers, the slices of a slab, what a
 * world block inside it does, the write guard, removal back to plain air),
 * explosions beside one, and Scale Frame bodies (a falling mob, falling
 * sand that lands as a block of its lattice) compared bit for bit with
 * size 1.
 *
 * Fine end (1/16, 1/32, paged lattices): falling sand of that lattice is
 * framed in the page holding it and lands as a block of its own lattice.
 */
public final class SelfTestRange implements SelfTestPart {
    private static final int O = SelfTestPart.origin(9);
    /**
     * Tick plan of the place phase. Late on purpose: the part force-loads
     * and generates a few hundred far chunks, and chunk loading queued in the
     * first ticks delays the chunks other parts expect to be loaded by tick 1.
     */
    private static final int T_FORCE = 300, T_BLOCKS = 320, T_REPAIR = 322, T_BLAST = 324, T_BUILD = 330, T_START = 340, TICKS = 60;
    /** A pair starts when the chunks of both bodies tick entities, at most this many ticks after T_START. */
    private static final int WAIT = 40, T_END = T_START + WAIT + TICKS + 1;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(),
            AIR = Blocks.AIR.defaultBlockState();
    private static final int FALL = 0, SAND = 1;
    private static final String[] SCENARIOS = {"falling mob", "falling sand"};

    private final List<Pair> pairs = new ArrayList<>();

    private static final class Pair {
        final int k, s, ax, ay, az;
        /** Absolute lattice cell of B's floor block. */
        int bx, by, bz;
        Entity a, b;
        int same, landedAt = -1, started = -1;
        String mismatch;
        boolean ground;
        double endY;

        Pair(int k, int s, int ax, int ay, int az) {
            this.k = k;
            this.s = s;
            this.ax = ax;
            this.ay = ay;
            this.az = az;
        }

        String name() {
            return SCENARIOS[s] + " at lattice " + k;
        }
    }

    @Override
    public String name() {
        return "R4 range";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R4 range: " + what);
    }

    private static boolean coarse(LatticeWorld w) {
        return w.maxLattice() >= 4;
    }

    private static boolean fine(LatticeWorld w) {
        return w.minLattice() <= -4;
    }

    private static int cell(int k, int world) {
        return k < 0 ? world << -k : world >> k;
    }

    /** The test block of lattice k: 16x at world (O, 224, O), 32x 128 blocks east of it. */
    private static Cell block(int k) {
        return new Cell(k, cell(k, O + (k - 4) * 128), cell(k, 224), cell(k, O));
    }

    /** The block the explosions are set off beside, 512 blocks south of everything else. */
    private static Cell blastBlock(int k) {
        return new Cell(k, cell(k, O + (k - 4) * 256), cell(k, 224), cell(k, O + 512));
    }

    /** The fixture placed by command and checked after the restart. */
    private static int[] fixture(int k) {
        return new int[]{O + (k - 4) * 128, 288, O + 256};
    }

    private static Block wool(int k) {
        return Blocks.WOOL.pick(k == 4 ? DyeColor.CYAN : DyeColor.MAGENTA);
    }

    private static void force(ServerLevel world, Box b, boolean on) {
        SelfTest.forceArea(world, b.minX() - 8, b.minZ() - 8, b.maxX() + 8, b.maxZ() + 8, on);
    }

    private static int count(ServerLevel world, Box vol, Predicate<BlockState> what) {
        int n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = vol.minX(); x < vol.maxX(); x++)
            for (int y = vol.minY(); y < vol.maxY(); y++)
                for (int z = vol.minZ(); z < vol.maxZ(); z++) if (what.test(world.getBlockState(p.set(x, y, z)))) n++;
        return n;
    }

    private static int covers(ServerLevel world, Box vol) {
        return count(world, vol, st -> st.getBlock() == GBBlocks.COVER);
    }

    private static int solid(ServerLevel world, Box vol) {
        return count(world, vol, st -> !st.isAir());
    }

    private static void clear(ServerLevel world, Box b) {
        SelfTestP3.clear(world, new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()));
    }

    // ------------------------------------------------------------------ place

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (!coarse(w) && !fine(w)) return;
        if (coarse(w)) {
            if (tick == T_FORCE) {
                for (int k = 4; k <= w.maxLattice(); k++) {
                    force(world, block(k).box(), true);
                    force(world, blastBlock(k).box(), true);
                    int[] f = fixture(k);
                    force(world, new Cell(k, cell(k, f[0]), cell(k, f[1]), cell(k, f[2])).box(), true);
                }
            } else if (tick == T_BLOCKS) {
                levels(server, world, w);
                for (int k = 4; k <= w.maxLattice(); k++) {
                    fixturePlace(server, world, w, k);
                    blockPlaced(server, world, w, k);
                }
            } else if (tick == T_REPAIR) {
                for (int k = 4; k <= w.maxLattice(); k++) blockRepaired(world, w, k);
            } else if (tick == T_BLAST) {
                for (int k = 4; k <= w.maxLattice(); k++) blast(world, w, k);
            }
        }
        if (tick == T_BUILD) build(world, w);
        else if (tick >= T_START && tick < T_END) {
            for (Pair p : pairs) {
                if (p.started < 0) {
                    if (tick <= T_START + WAIT && spawn(world, p)) p.started = tick;
                } else if (tick - p.started <= TICKS) compare(p);
            }
        } else if (tick == T_END) {
            finish(world, w);
            if (coarse(w)) {
                for (int k = 4; k <= w.maxLattice(); k++) {
                    force(world, block(k).box(), false);
                    force(world, blastBlock(k).box(), false);
                    int[] f = fixture(k);
                    force(world, new Cell(k, cell(k, f[0]), cell(k, f[1]), cell(k, f[2])).box(), false);
                }
            }
        }
    }

    /** Geometry of lattices 4 and 5 in the Overworld and the Nether; their levels exist, tick after their world and are hidden. */
    private static void levels(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        ServerLevel nether = server.getLevel(Level.NETHER);
        LatticeWorld nw = nether == null ? null : LatticeWorld.of(nether);
        // {minY, height, logical height}: the whole parent is covered, in whole chunk sections
        int[][] overworld = {{-16, 48, 24}, {-16, 32, 12}}, hell = {{0, 16, 8}, {0, 16, 4}};
        List<String> order = new ArrayList<>();
        for (ServerLevel l : server.getAllLevels()) order.add(l.dimension().identifier().toString());
        for (int k = 4; k <= w.maxLattice(); k++) {
            LatticeGeometry g = w.geometry(k), n = nw == null ? null : nw.geometry(k);
            int[] eg = overworld[k - 4], en = hell[k - 4];
            check(g != null && g.minY() == eg[0] && g.height() == eg[1] && g.logicalHeight() == eg[2] && g.yOffset() == 0
                            && (g.minY() << k) <= world.getMinY() && ((g.minY() + g.height()) << k) > world.getMaxY(),
                    (1 << k) + "x Overworld geometry covers the world " + g);
            check(n != null && n.minY() == en[0] && n.height() == en[1] && n.logicalHeight() == en[2] && n.yOffset() == 0,
                    (1 << k) + "x Nether geometry " + n);
            LatticeLevel l = w.latticeOrCreate(k), nl = nw == null ? null : nw.latticeOrCreate(k);
            ServerLevel byKey = server.getLevel(LatticeLevels.key(world.dimension(), k, 0, 0));
            boolean exist = l != null && byKey == l && l.lattice() == k && l.parent() == world
                    && nl != null && nl.lattice() == k && nl.parent() == nether && nl.getMinY() == en[0] && nl.getHeight() == en[1];
            check(exist, "the " + (1 << k) + "x levels of the Overworld and the Nether exist and are server levels");
            order.clear();
            for (ServerLevel sl : server.getAllLevels()) order.add(sl.dimension().identifier().toString());
            int at = order.indexOf(LatticeLevels.key(world.dimension(), k, 0, 0).identifier().toString());
            int parentAt = order.indexOf(world.dimension().identifier().toString());
            boolean after = at > parentAt;
            String prefix = "lilliput_unbound:lattice/" + world.dimension().identifier().getNamespace() + "/" + world.dimension().identifier().getPath() + "/";
            for (int i = parentAt + 1; i < at && after; i++) after = order.get(i).startsWith(prefix);
            check(after, "the " + (1 << k) + "x level ticks right after its world, among its lattices (" + parentAt + ", " + at + ")");
            check(!server.levelKeys().contains(LatticeLevels.key(world.dimension(), k, 0, 0)), "the " + (1 << k) + "x level is not offered as a dimension");
        }
    }

    private static void fixturePlace(MinecraftServer server, ServerLevel world, LatticeWorld w, int k) {
        int[] f = fixture(k);
        SelfTest.command(server, "lilliput_unbound place " + k + " " + f[0] + " " + f[1] + " " + f[2] + " " + BuiltInRegistries.BLOCK.getKey(wool(k)));
        fixtureCheck(world, w, k, "/lilliput_unbound place puts a block at lattice " + k);
    }

    private static void fixtureCheck(ServerLevel world, LatticeWorld w, int k, String what) {
        int[] f = fixture(k);
        Cell c = new Cell(k, cell(k, f[0]), cell(k, f[1]), cell(k, f[2]));
        Info<BlockState> info = w.classify(k, c.x(), c.y(), c.z());
        int n = covers(world, c.box()), all = 1 << (3 * k);
        check(info.kind() == Kind.REAL && info.state().getBlock() == wool(k) && n == all, what + " (" + info.kind() + " " + info.state() + ", " + n + " of " + all + " covers)");
    }

    /** One block of lattice k: covers, shapes through the covers, slices, refusals, the guard; ends with a /setblock into it. */
    private static void blockPlaced(MinecraftServer server, ServerLevel world, LatticeWorld w, int k) {
        String name = (1 << k) + "x";
        Cell c = block(k);
        Box vol = c.box();
        int size = 1 << k, all = 1 << (3 * k);
        clear(world, vol);
        LatticeLevel l = w.latticeOrCreate(k);
        BlockPos lp = l.levelPos(c.x(), c.y(), c.z());

        check(w.place(k, c.x(), c.y(), c.z(), STONE, false) == null && l.rawState(lp) == STONE, "place a " + name + " stone");
        int n = covers(world, vol);
        Info<BlockState> inner = w.classify(0, vol.minX() + size / 2, vol.minY() + size / 2, vol.minZ() + size / 2);
        check(n == all && inner.kind() == Kind.COVERED && inner.owner().equals(c) && inner.state() == STONE,
                "a " + name + " block covers its " + all + " world cells (" + n + "; the middle one is " + inner.kind() + " by " + inner.owner() + ")");
        SelfTest.noViolations(w, vol.inflate(1), "R4 range: the " + name + " block leaves a valid tree");

        // shapes through the covers: the top face carries, the outline is the block's
        BlockPos top = new BlockPos(vol.minX() + 1, vol.maxY() - 1, vol.minZ() + 1);
        VoxelShape collision = world.getBlockState(top).getCollisionShape(world, top), outline = world.getBlockState(top).getShape(world, top);
        boolean full = !collision.isEmpty() && collision.min(Direction.Axis.Y) == 0.0D && collision.max(Direction.Axis.Y) == 1.0D;
        boolean stands = !world.noCollision(new AABB(top.getX() + 0.1, top.getY() + 0.1, top.getZ() + 0.1, top.getX() + 0.9, top.getY() + 0.9, top.getZ() + 0.9))
                && world.noCollision(new AABB(top.getX() + 0.1, vol.maxY() + 0.01, top.getZ() + 0.1, top.getX() + 0.9, vol.maxY() + 0.9, top.getZ() + 0.9));
        check(full && stands && !outline.isEmpty(), "a cover of the " + name + " stone collides and is outlined like stone (collision " + collision.bounds()
                + ", world queries " + stands + ", outline empty " + outline.isEmpty() + ")");

        // a slab: the covers of its lower half are solid, those of the upper half empty
        boolean swapped = w.place(k, c.x(), c.y(), c.z(), Blocks.STONE_SLAB.defaultBlockState(), true) == null;
        SelfTest.settle(w);
        int mid = vol.minY() + size / 2;
        BlockPos low = new BlockPos(vol.minX() + 1, mid - 1, vol.minZ() + 1), high = low.above();
        VoxelShape lowShape = world.getBlockState(low).getCollisionShape(world, low), highShape = world.getBlockState(high).getCollisionShape(world, high);
        check(swapped && covers(world, vol) == all && !lowShape.isEmpty() && lowShape.max(Direction.Axis.Y) == 1.0D && highShape.isEmpty(),
                "a " + name + " slab: covers of its lower half collide, covers of its upper half don't (" + (lowShape.isEmpty() ? "empty" : lowShape.bounds())
                        + ", " + (highShape.isEmpty() ? "empty" : highShape.bounds()) + ")");
        check(w.place(k, c.x(), c.y(), c.z(), STONE, true) == null, "the " + name + " slab becomes stone again");

        // nothing goes into it unforced
        int ix = vol.minX() + 3, iy = vol.minY() + 5, iz = vol.minZ() + 7;
        String world0 = w.place(0, ix, iy, iz, DIRT, false), half = w.place(-1, ix << 1, iy << 1, iz << 1, DIRT, false);
        String smaller = w.place(k - 1, c.x() << 1, c.y() << 1, c.z() << 1, DIRT, false);
        check(world0 != null && half != null && smaller != null && covers(world, vol) == all,
                "a normal, a 1/2 and a " + (size / 2) + "x block can't go into a " + name + " block unforced (" + world0 + "; " + half + "; " + smaller + ")");

        // forced, a world block takes the big block whole (D15: big blocks are never chipped); it stands alone
        boolean forced = w.place(0, ix, iy, iz, DIRT, true) == null;
        SelfTest.settle(w);
        int left = solid(world, vol);
        check(forced && l.rawState(lp).isAir() && left == 1 && world.getBlockState(new BlockPos(ix, iy, iz)) == DIRT,
                "forced, a normal block inside takes the " + name + " block whole and stands alone (" + left + " non-air cells left)");
        SelfTest.noViolations(w, vol.inflate(1), "R4 range: the tree is valid after the forced block in the " + name + " block");
        String occupied = w.place(k, c.x(), c.y(), c.z(), STONE, false);
        check(occupied != null && solid(world, vol) == 1, "a " + name + " block can't go over a normal block unforced (" + occupied + ")");
        check(w.place(k, c.x(), c.y(), c.z(), STONE, true) == null && covers(world, vol) == all, "forced, the " + name + " block replaces the normal block");

        // removal: plain air again
        check(w.remove(k, c.x(), c.y(), c.z()) == null && l.rawState(lp).isAir() && solid(world, vol) == 0,
                "removing the " + name + " block leaves " + all + " cells of normal air");
        SelfTest.noViolations(w, vol.inflate(1), "R4 range: the tree is valid after removing the " + name + " block");

        // the write guard: vanilla code in the level may put a block only into an empty volume
        boolean wrote = l.setBlock(lp, STONE, Block.UPDATE_ALL);
        int guarded = covers(world, vol);
        boolean took = l.setBlock(lp, AIR, Block.UPDATE_ALL);
        int after = solid(world, vol);
        world.setBlock(new BlockPos(ix, iy, iz), STONE, Block.UPDATE_ALL);
        boolean refused = !l.setBlock(lp, STONE, Block.UPDATE_ALL);
        world.setBlock(new BlockPos(ix, iy, iz), AIR, Block.UPDATE_ALL);
        check(wrote && guarded == all && took && after == 0 && refused,
                "a " + name + " write by vanilla code covers an empty volume, uncovers it when it goes, and is refused over a normal stone (" + wrote + ", "
                        + guarded + ", " + took + ", " + after + ", " + refused + ")");

        // for the next step: a block again, and a /setblock over one of its covers
        check(w.place(k, c.x(), c.y(), c.z(), STONE, false) == null, "place the " + name + " stone again");
        SelfTest.command(server, "setblock " + ix + " " + iy + " " + iz + " minecraft:dirt");
    }

    /** Two ticks after the /setblock over a cover: the new block stands, the big block went whole. */
    private static void blockRepaired(ServerLevel world, LatticeWorld w, int k) {
        String name = (1 << k) + "x";
        Cell c = block(k);
        Box vol = c.box();
        LatticeLevel l = w.latticeOrCreate(k);
        SelfTest.settle(w);
        int left = solid(world, vol);
        BlockPos dirt = new BlockPos(vol.minX() + 3, vol.minY() + 5, vol.minZ() + 7);
        check(world.getBlockState(dirt) == DIRT && left == 1 && l.rawState(l.levelPos(c.x(), c.y(), c.z())).isAir(),
                "/setblock over a cover of the " + name + " block: the new block stands, the " + name + " block went whole (" + left + " non-air cells left)");
        world.setBlock(dirt, AIR, Block.UPDATE_ALL);
        SelfTest.noViolations(w, vol.inflate(1), "R4 range: the tree is valid after the /setblock into the " + name + " block");
    }

    /**
     * Explosions beside a block of lattice k (8.5): TNT (power 4) is power
     * 4 / 2^k for it and leaves it whole with every cover, while the world
     * block beside it goes; a blast of power 2^k is power 1 for it and
     * takes a block of glass whole.
     */
    private static void blast(ServerLevel world, LatticeWorld w, int k) {
        String name = (1 << k) + "x";
        Cell c = blastBlock(k);
        Box vol = c.box();
        int size = 1 << k, all = 1 << (3 * k);
        clear(world, vol);
        LatticeLevel l = w.latticeOrCreate(k);
        BlockPos lp = l.levelPos(c.x(), c.y(), c.z());
        int my = vol.minY() + size / 2, mz = vol.minZ() + size / 2;
        BlockPos probe = new BlockPos(vol.minX() - 3, my, mz);
        boolean placed = w.place(k, c.x(), c.y(), c.z(), STONE, false) == null;
        world.setBlock(probe, DIRT, Block.UPDATE_ALL);
        world.explode(null, vol.minX() - 1.5D, my + 0.5D, mz + 0.5D, 4.0F, Level.ExplosionInteraction.TNT);
        SelfTest.settle(w);
        int n = covers(world, vol);
        check(placed && l.rawState(lp) == STONE && n == all && world.getBlockState(probe).isAir(),
                "TNT beside a " + name + " stone takes the normal block next to it and leaves the " + name + " block with all its covers (" + n + " of " + all
                        + ", probe " + world.getBlockState(probe) + ")");
        SelfTest.noViolations(w, vol.inflate(2), "R4 range: the tree is valid after TNT beside the " + name + " block");

        boolean glass = w.place(k, c.x(), c.y(), c.z(), Blocks.GLASS.defaultBlockState(), true) == null;
        world.explode(null, vol.minX() - 1.5D, my + 0.5D, mz + 0.5D, (float) size, Level.ExplosionInteraction.TNT);
        SelfTest.settle(w);
        int left = solid(world, vol);
        check(glass && l.rawState(lp).isAir() && left == 0,
                "a blast of power " + size + " beside a " + name + " glass takes it whole: its volume is normal air (" + l.rawState(lp) + ", " + left + " non-air cells)");
        SelfTest.noViolations(w, vol.inflate(2), "R4 range: the tree is valid after the blast that took the " + name + " block");
    }

    // ------------------------------------------------------------------ bodies

    /** Absolute lattice y of region A's y 0 in region B, and for a paged lattice the page chosen (well above the terrain). */
    private static int offY(LatticeWorld w, int k, int ay) {
        if (k > 0) return 0;
        LatticePages p = w.pages(k);
        if (p == null) {
            LatticeGeometry g = w.geometry(k);
            return g == null ? 0 : g.yOffset();
        }
        for (int n = 0; n < p.count(); n++) if (Math.scalb((double) (ay + p.yOffset(n)), k) >= 120.0D) return p.yOffset(n);
        return p.yOffset(p.count() - 1);
    }

    private void build(ServerLevel world, LatticeWorld w) {
        List<int[]> todo = new ArrayList<>(); // {k, scenario}
        for (int k = 4; k <= w.maxLattice(); k++) {
            todo.add(new int[]{k, FALL});
            todo.add(new int[]{k, SAND});
        }
        for (int k = w.minLattice(); k <= -4; k++) todo.add(new int[]{k, SAND});
        boolean placed = true;
        for (int i = 0; i < todo.size(); i++) {
            int k = todo.get(i)[0];
            // frame y 8 at the coarse lattices (a floor at world y 7 * 2^k), 100 at the fine ones; A's y is B's frame y (D49)
            Pair p = new Pair(k, todo.get(i)[1], O + 64 + 16 * i, k > 0 ? 8 : 100, O + 64);
            pairs.add(p);
            // A: a sealed stone box around a one-block floor
            SelfTest.forceArea(world, p.ax - 4, p.az - 4, p.ax + 5, p.az + 5, true);
            for (int x = p.ax - 3; x <= p.ax + 3; x++)
                for (int z = p.az - 3; z <= p.az + 3; z++)
                    for (int y = p.ay - 2; y <= p.ay + 7; y++) {
                        boolean shell = Math.abs(x - p.ax) == 3 || Math.abs(z - p.az) == 3 || y == p.ay - 2 || y == p.ay + 7;
                        world.setBlock(new BlockPos(x, y, z), shell || (x == p.ax && z == p.az && y == p.ay - 1) ? STONE : AIR, Block.UPDATE_CLIENTS);
                    }
            // B: the same floor block in lattice k, with free space over it
            int off = k < 0 ? LatticeLevel.HALF : 0;
            p.bx = p.ax + off;
            p.by = p.ay - 1 + offY(w, k, p.ay);
            p.bz = p.az + off;
            AABB room = new AABB(Math.scalb(p.bx - 1.0D, k), Math.scalb(p.by - 1.0D, k), Math.scalb(p.bz - 1.0D, k),
                    Math.scalb(p.bx + 2.0D, k), Math.min(world.getMaxY() + 1, Math.scalb(p.by + 7.0D, k)), Math.scalb(p.bz + 2.0D, k));
            if (k > 0) room = new AABB(Math.scalb((double) p.bx, k), Math.scalb((double) p.by, k), Math.scalb((double) p.bz, k),
                    Math.scalb(p.bx + 1.0D, k), room.maxY, Math.scalb(p.bz + 1.0D, k));
            SelfTest.forceArea(world, (int) Math.floor(room.minX) - 8, (int) Math.floor(room.minZ) - 8, (int) Math.ceil(room.maxX) + 8, (int) Math.ceil(room.maxZ) + 8, true);
            SelfTestP3.clear(world, room);
            String err = w.place(k, p.bx, p.by, p.bz, STONE, true);
            if (err != null) {
                placed = false;
                check(false, p.name() + ": lattice placement refused (" + err + ")");
            }
        }
        SelfTest.settle(w);
        if (!pairs.isEmpty()) check(placed, "the body scenarios are built in the world and through the octree");
    }

    /**
     * Spawns a pair's two bodies once both their chunks tick entities (B's
     * were forced a few ticks ago and may still be loading): the bodies must
     * take their first tick together to be comparable tick by tick.
     */
    private static boolean spawn(ServerLevel world, Pair p) {
        double h = p.s == FALL ? 4.0D : 3.0D;
        Vec3 at = new Vec3(p.ax + 0.5D, p.ay + h, p.az + 0.5D);
        Vec3 bw = new Vec3(Math.scalb(p.bx + 0.5D, p.k), Math.scalb(p.by + 1.0D + h, p.k), Math.scalb(p.bz + 0.5D, p.k));
        if (!world.isPositionEntityTicking(BlockPos.containing(at)) || !world.isPositionEntityTicking(BlockPos.containing(bw))) return false;
        p.a = body(world, p, at, false);
        p.b = body(world, p, bw, true);
        return true;
    }

    private static Entity body(ServerLevel world, Pair p, Vec3 at, boolean scaled) {
        Entity e;
        if (p.s == FALL) {
            Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
            if (scaled) Bodies.setTestSize(pig, Math.scalb(1.0D, p.k));
            pig.refreshDimensions();
            pig.setPersistenceRequired();
            pig.setSilent(true);
            pig.setPermanentlyInvulnerable(true);
            pig.getGoalSelector().removeAllGoals(g -> true);
            e = pig;
        } else {
            e = EntityTypes.FALLING_BLOCK.create(world, EntitySpawnReason.COMMAND);
            if (scaled) e.addTag(Exporter.HOME + p.k);
        }
        e.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        e.setDeltaMovement(Vec3.ZERO);
        world.addFreshEntity(e);
        return e;
    }

    private static void compare(Pair p) {
        if (p.mismatch != null || p.landedAt >= 0) return;
        if (p.a.isRemoved() || p.b.isRemoved()) {
            if (p.s == SAND && p.a.isRemoved() && p.b.isRemoved()) p.landedAt = p.same;
            else p.mismatch = "tick " + p.same + ": one body was removed (size 1 " + p.a.isRemoved() + ", lattice " + p.b.isRemoved() + ")";
            return;
        }
        String m = difference(p);
        if (m != null) {
            p.mismatch = "tick " + p.same + ": " + m;
            return;
        }
        p.same++;
        p.ground = p.a.onGround();
        p.endY = p.a.getY() - p.ay;
    }

    /** What differs between the size-1 body and the lattice body in its frame, or null (as SelfTestP3Gaps compares). */
    private static String difference(Pair p) {
        ScaleFrame.State st = ScaleFrame.state(p.b);
        if (st == null || st.lattice() != p.k || st.frameLevel() == null || st.frameLevel().lattice() != p.k)
            return "the lattice body is not in lattice " + p.k + "'s frame (" + (st == null ? "no frame" : st.lattice()) + ")";
        Vec3 pa = p.a.position(), fb = st.framePosition();
        Vec3 va = p.a.getDeltaMovement(), vb = p.b.getDeltaMovement().scale(Math.scalb(1.0D, -p.k));
        Vec3 wb = p.b.position(), wexp = ScaleFrame.toWorld(st.frameLevel(), pa);
        if (!SelfTestP3.bits(pa, fb)) return "position " + pa + " vs frame " + fb;
        if (!SelfTestP3.bits(va, vb)) return "velocity " + va + " vs " + vb;
        if (Math.abs(wb.x - wexp.x) > Math.ulp(wexp.x) || Math.abs(wb.y - wexp.y) > Math.ulp(wexp.y) || Math.abs(wb.z - wexp.z) > Math.ulp(wexp.z))
            return "world position " + wb + " vs " + wexp;
        if (p.a.onGround() != p.b.onGround()) return "onGround " + p.a.onGround() + " vs " + p.b.onGround();
        if (p.a.verticalCollisionBelow != p.b.verticalCollisionBelow) return "verticalCollisionBelow";
        if (Double.compare(p.a.fallDistance, Math.scalb(p.b.fallDistance, -p.k)) != 0)
            return "fallDistance " + p.a.fallDistance + " vs " + Math.scalb(p.b.fallDistance, -p.k);
        if (Math.abs(p.b.getBbWidth() - p.a.getBbWidth() * Math.scalb(1.0F, p.k)) > 1e-6F * Math.scalb(1.0F, Math.max(p.k, 0)))
            return "width " + p.b.getBbWidth() + " vs " + p.a.getBbWidth() + " x 2^" + p.k;
        return null;
    }

    private void finish(ServerLevel world, LatticeWorld w) {
        for (Pair p : pairs) {
            if (p.started < 0) p.mismatch = "the bodies' chunks never ticked entities";
            boolean all = p.mismatch == null && (p.same == TICKS || p.s == SAND && p.landedAt > 5);
            check(all, p.name() + ": the lattice body moves bit-identically to size 1 in its frame for " + p.same + "/"
                    + (p.s == SAND && p.landedAt >= 0 ? p.landedAt : TICKS) + " ticks" + (p.mismatch == null ? "" : " (first mismatch at " + p.mismatch + ")"));
            String what;
            if (p.s == FALL) {
                what = p.ground && p.endY == 0.0D ? null : "didn't land on the floor (" + p.endY + ")";
            } else {
                BlockState a = world.getBlockState(new BlockPos(p.ax, p.ay, p.az));
                Info<BlockState> b = w.classify(p.k, p.bx, p.by + 1, p.bz);
                boolean own = b.kind() == Kind.REAL && b.state().is(Blocks.SAND);
                int n = p.k > 0 ? covers(world, new Cell(p.k, p.bx, p.by + 1, p.bz).box()) : 0, want = p.k > 0 ? 1 << (3 * p.k) : 0;
                LatticeLevel l = w.tileAt(p.k, p.bx, p.by + 1, p.bz);
                String page = w.pages(p.k) == null ? "" : ", page " + (l == null ? null : l.page()) + " of " + w.pages(p.k).count();
                what = p.landedAt > 5 && a.is(Blocks.SAND) && own && n == want ? null
                        : "the sand didn't land as a block of its own lattice (after " + p.landedAt + " ticks; world " + a + ", lattice " + b.kind() + " " + b.state()
                        + ", " + n + " of " + want + " covers" + page + ")";
            }
            check(what == null, p.name() + ": the scenario happened" + (what == null ? "" : " - " + what));
            Box around = new Cell(p.k, p.bx, p.by + 1, p.bz).box();
            SelfTest.noViolations(w, around.inflate(1), "R4 range: " + p.name() + " leaves a valid tree");
            for (Entity e : new Entity[]{p.a, p.b}) {
                if (e == null) continue;
                Bodies.setTestSize(e, null);
                if (!e.isRemoved()) e.discard();
            }
            SelfTest.forceArea(world, p.ax - 4, p.az - 4, p.ax + 5, p.az + 5, false);
            Box floor = new Cell(p.k, p.bx, p.by, p.bz).box();
            SelfTest.forceArea(world, floor.minX() - 40, floor.minZ() - 40, floor.maxX() + 40, floor.maxZ() + 40, false);
        }
    }

    // ------------------------------------------------------------------ verify

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (!coarse(w)) return;
        if (tick == 0) {
            for (int k = 4; k <= w.maxLattice(); k++) {
                int[] f = fixture(k);
                force(world, new Cell(k, cell(k, f[0]), cell(k, f[1]), cell(k, f[2])).box(), true);
            }
        } else if (tick == 5) {
            ServerLevel nether = server.getLevel(Level.NETHER);
            for (int k = 4; k <= w.maxLattice(); k++) {
                boolean back = server.getLevel(LatticeLevels.key(world.dimension(), k, 0, 0)) instanceof LatticeLevel l && w.lattice(k) == l;
                check(back, "the " + (1 << k) + "x level of the Overworld came back after the restart");
                fixtureCheck(world, w, k, "the lattice " + k + " block placed by command survived the restart");
                int[] f = fixture(k);
                Box vol = new Cell(k, cell(k, f[0]), cell(k, f[1]), cell(k, f[2])).box();
                SelfTest.noViolations(w, vol.inflate(1), "R4 range: the restored tree is valid at the lattice " + k + " block");
                force(world, vol, false);
            }
            if (nether == null) check(false, "the server has no Nether");
        }
    }
}
