package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * P3 rest self-test of lattice portals (DESIGN.md 8.6; D143). For lattices
 * -3, -1 and +1 a nether portal is built in the Overworld through the
 * octree; a body of size 2^k standing in it must arrive in the Nether in a
 * portal of the same lattice, made at the matching point (a prepared cave);
 * a second body must find that portal instead of making another; a body
 * sent back must come out of the first portal. After the restart the
 * Nether's lattice portals must still stand. Also: fire lights an obsidian
 * frame of lattice -3.
 */
final class SelfTestP3Portals {
    private static final int[] LATTICES = {-3, -1, 1};
    private static final int X0 = SelfTestPart.origin(1) + 200, Z0 = SelfTestPart.origin(1) + 256 + 120, Y = 100;
    /** The Nether's prepared cave: floor top and ceiling (world y), half width. */
    private static final int CAVE_FLOOR = 100, CAVE_TOP = 124, CAVE_R = 12;
    private static final int BUILD = 4, GO = 240, STEP = 10;

    private final List<Site> sites = new ArrayList<>();
    private boolean lit;
    /**
     * Where each body was when it was first seen on the other side, by tag
     * (R4 range, D183). A dimension change makes a new entity: the body that
     * arrives is a pig with its goals back and without the test size, and in
     * the ticks until the check it may stroll out of the portal block (a
     * world pig leaves a 1/8 block in two ticks). So an arrival is taken at
     * the end of the tick it happened in, and the body is switched off.
     */
    private final java.util.Map<String, Vec3> arrivals = new java.util.HashMap<>();

    private static final class Site {
        final int k, bx, bz;
        /** Absolute lattice cell of the Overworld portal's lower inside corner. */
        final int cx, cy, cz;
        @Nullable Vec3 arrival;
        @Nullable String problem;

        Site(int k, int bx, int bz) {
            this.k = k;
            this.bx = bx;
            this.bz = bz;
            this.cx = cell(k, bx);
            this.cy = cell(k, Y) + 1;
            this.cz = cell(k, bz);
        }

        /** Where a body stands in the Overworld portal (world coordinates): between its two columns, on its bottom row. */
        Vec3 inPortal() {
            return new Vec3(Math.scalb(cx + 1.0D, k), Math.scalb((double) cy, k), Math.scalb(cz + 0.5D, k));
        }

        String tag(int n) {
            return "gb_p3c_portal_" + (k + 8) + "_" + n;
        }
    }

    private static int cell(int k, double world) {
        return Mth.floor(Math.scalb(world, -k));
    }

    private static List<Site> all() {
        List<Site> out = new ArrayList<>();
        // 400 blocks apart: the matching points in the Nether are then 50 apart, each with its own cave
        for (int i = 0; i < LATTICES.length; i++) out.add(new Site(LATTICES[i], X0 + 400 * i, Z0));
        return out;
    }

    void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether == null) {
            if (tick == BUILD) SelfTest.check(false, "P3 rest portals: the server has no Nether");
            return;
        }
        if (tick > GO && tick <= GO + 3 * STEP) {
            for (Site s : sites) {
                for (int n = 1; n <= 3; n++) {
                    String tag = s.tag(n);
                    if (arrivals.containsKey(tag)) continue;
                    Pig p = arrived(n == 3 ? world : nether, tag);
                    if (p == null) continue;
                    arrivals.put(tag, p.position());
                    gulliverblocks.GulliverBlocks.LOGGER.info("P3 rest portals: {} arrived at tick {} at {} as a new entity with {} goals, test size {}, moving {}",
                            tag, tick, p.position(), p.getGoalSelector().getAvailableGoals().size(), Bodies.testSize(p), p.getDeltaMovement());
                    p.setNoAi(true);
                }
            }
        }
        if (tick == BUILD) build(world, w, nether);
        else if (tick == GO) {
            light(world, w);
            for (Site s : sites) pig(world, s.inPortal(), s.k, s.tag(1));
        } else if (tick == GO + STEP) {
            for (Site s : sites) {
                Pig p = arrived(nether, s.tag(1));
                if (p == null) s.problem = "the first body never arrived in the Nether";
                else {
                    s.arrival = arrivals.getOrDefault(s.tag(1), p.position());
                    check(s, nether, s.arrival, "first arrival");
                    p.discard();
                }
                pig(world, s.inPortal(), s.k, s.tag(2));
            }
        } else if (tick == GO + 2 * STEP) {
            for (Site s : sites) {
                Pig p = arrived(nether, s.tag(2));
                if (p == null) note(s, "the second body never arrived in the Nether");
                else {
                    check(s, nether, arrivals.getOrDefault(s.tag(2), p.position()), "second arrival");
                    p.discard();
                }
                if (s.arrival != null) pig(nether, s.arrival, s.k, s.tag(3));
            }
        } else if (tick == GO + 3 * STEP) {
            for (Site s : sites) {
                Pig p = arrived(world, s.tag(3));
                if (p == null) note(s, "the body sent back never arrived in the Overworld");
                else {
                    int n = count(w, s.k, s.cx, s.cy, s.cz);
                    boolean in = portalAt(w, s.k, arrivals.getOrDefault(s.tag(3), p.position()));
                    if (!in || n != 6) note(s, "the body sent back is not in the first portal (in a lattice portal " + in + ", portal blocks there " + n + ")");
                    p.discard();
                }
                SelfTest.check(s.problem == null, "P3 rest portals: a 2^" + s.k + " body in a lattice " + s.k + " portal arrives in a lattice " + s.k
                        + " portal in the Nether, made once at the matching point, and comes back through it" + (s.problem == null ? "" : " - " + s.problem));
            }
            SelfTest.check(lit, "P3 rest portals: fire lights an obsidian frame of lattice -3 (six portal blocks)");
            release(world, nether);
        }
    }

    void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick != 20) return;
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether == null) return;
        LatticeWorld nw = LatticeWorld.of(nether);
        StringBuilder got = new StringBuilder();
        boolean ok = true;
        for (Site s : all()) {
            Vec3 m = match(s);
            int there = count(nw, s.k, cell(s.k, m.x), cell(s.k, CAVE_FLOOR) + 1, cell(s.k, m.z)), here = count(w, s.k, s.cx, s.cy, s.cz);
            ok &= there == 6 && here == 6;
            got.append(got.isEmpty() ? "" : ", ").append(s.k).append(": ").append(here).append(" + ").append(there);
        }
        SelfTest.check(ok, "P3 rest portals: after the restart the lattice portals stand in both dimensions, six portal blocks each (" + got + ")");
    }

    /** The Nether point matching a site's portal. */
    private static Vec3 match(Site s) {
        Vec3 at = s.inPortal();
        return new Vec3(at.x / 8.0D, at.y, at.z / 8.0D);
    }

    // ------------------------------------------------------------------ building

    private void build(ServerLevel world, LatticeWorld w, ServerLevel nether) {
        sites.addAll(all());
        boolean placed = true;
        for (Site s : sites) {
            SelfTest.forceArea(world, s.bx - 8, s.bz - 8, s.bx + 24, s.bz + 24, true);
            SelfTestP3.clear(world, new AABB(s.bx - 8, Y - 4, s.bz - 8, s.bx + 24, Y + 14, s.bz + 24));
            placed &= frame(w, s.k, s.cx, s.cy, s.cz, true);
            // the Nether: a closed cave around the matching point, its floor at the portal's height
            Vec3 m = match(s);
            int mx = Mth.floor(m.x), mz = Mth.floor(m.z);
            SelfTest.forceArea(nether, mx - CAVE_R - 2, mz - CAVE_R - 2, mx + CAVE_R + 2, mz + CAVE_R + 2, true);
            BlockState rock = Blocks.NETHERRACK.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
            for (int x = mx - CAVE_R - 1; x <= mx + CAVE_R + 1; x++)
                for (int z = mz - CAVE_R - 1; z <= mz + CAVE_R + 1; z++)
                    for (int y = CAVE_FLOOR - 2; y <= CAVE_TOP; y++) {
                        boolean shell = y < CAVE_FLOOR || y == CAVE_TOP || Math.abs(x - mx) > CAVE_R || Math.abs(z - mz) > CAVE_R;
                        nether.setBlock(new BlockPos(x, y, z), shell ? rock : air, Block.UPDATE_CLIENTS);
                    }
        }
        // an unlit frame of lattice -3 beside the first site's portal
        Site first = sites.get(0);
        placed &= frame(w, -3, first.cx, first.cy, first.cz + 40, false);
        SelfTest.settle(w);
        SelfTest.check(placed, "P3 rest portals: portal frames of lattices -3, -1 and 1 are built through the octree");
    }

    /** A floor, a 4 x 5 obsidian frame along x and (lit) its six portal blocks; (cx, cy, cz) is the lower inside corner. */
    private static boolean frame(LatticeWorld w, int k, int cx, int cy, int cz, boolean lit) {
        boolean ok = true;
        BlockState stone = Blocks.STONE.defaultBlockState(), obsidian = Blocks.OBSIDIAN.defaultBlockState();
        BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, net.minecraft.core.Direction.Axis.X);
        for (int x = -3; x <= 4; x++) for (int z = -2; z <= 2; z++) ok &= w.place(k, cx + x, cy - 2, cz + z, stone, false) == null;
        for (int x = -1; x <= 2; x++)
            for (int y = -1; y <= 3; y++)
                if (x == -1 || x == 2 || y == -1 || y == 3) ok &= w.place(k, cx + x, cy + y, cz, obsidian, false) == null;
        if (lit) for (int x = 0; x <= 1; x++) for (int y = 0; y <= 2; y++) ok &= w.place(k, cx + x, cy + y, cz, portal, false) == null;
        return ok;
    }

    private void light(ServerLevel world, LatticeWorld w) {
        Site first = sites.get(0);
        int cz = first.cz + 40;
        LatticeLevel l = w.levelOrCreate(-3, first.cx, first.cy, cz);
        if (l == null) return;
        l.setBlockAndUpdate(l.levelPos(first.cx, first.cy, cz), Blocks.FIRE.defaultBlockState());
        lit = count(w, -3, first.cx, first.cy, cz) == 6;
    }

    private void release(ServerLevel world, ServerLevel nether) {
        for (Site s : sites) {
            SelfTest.forceArea(world, s.bx - 8, s.bz - 8, s.bx + 24, s.bz + 24, false);
            Vec3 m = match(s);
            int mx = Mth.floor(m.x), mz = Mth.floor(m.z);
            SelfTest.forceArea(nether, mx - CAVE_R - 2, mz - CAVE_R - 2, mx + CAVE_R + 2, mz + CAVE_R + 2, false);
        }
    }

    // ------------------------------------------------------------------ bodies and checks

    private static void pig(ServerLevel level, Vec3 at, int k, String tag) {
        Pig pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        Bodies.setTestSize(pig, Math.scalb(1.0D, k));
        pig.refreshDimensions();
        pig.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        pig.setPersistenceRequired();
        pig.setSilent(true);
        pig.setPermanentlyInvulnerable(true);
        pig.getGoalSelector().removeAllGoals(g -> true);
        pig.addTag(tag);
        level.addFreshEntity(pig);
    }

    private static @Nullable Pig arrived(ServerLevel level, String tag) {
        List<? extends Pig> found = level.getEntities(EntityTypeTest.forClass(Pig.class), p -> p.entityTags().contains(tag));
        return found.isEmpty() ? null : found.get(0);
    }

    private static void note(Site s, String problem) {
        if (s.problem == null) s.problem = problem;
    }

    /** An arrival in the Nether: inside a portal block of lattice k, near the matching point, one portal only, and no normal portal. */
    private static void check(Site s, ServerLevel nether, Vec3 at, String what) {
        LatticeWorld nw = LatticeWorld.of(nether);
        Vec3 m = match(s);
        boolean in = portalAt(nw, s.k, at);
        int n = count(nw, s.k, cell(s.k, m.x), cell(s.k, CAVE_FLOOR) + 1, cell(s.k, m.z));
        boolean normal = nether.getBlockState(BlockPos.containing(at)).is(Blocks.NETHER_PORTAL);
        double far = Math.max(Math.abs(at.x - m.x), Math.abs(at.z - m.z)) / Math.scalb(1.0D, s.k);
        if (!in || n != 6 || normal || far > 20.0D)
            note(s, what + " at " + at + ": in a lattice portal " + in + ", lattice portal blocks around the matching point " + n
                    + " (6), in a normal portal " + normal + ", " + far + " lattice blocks from the matching point");
    }

    private static boolean portalAt(LatticeWorld w, int k, Vec3 at) {
        LatticeOctree.Info<BlockState> info = w.classify(k, cell(k, at.x), cell(k, at.y + Math.scalb(0.25D, k)), cell(k, at.z));
        return info.kind() == LatticeOctree.Kind.REAL && info.state().is(Blocks.NETHER_PORTAL);
    }

    /** Portal blocks of lattice k within 18 cells sideways and from 2 below to 8 above the cell. */
    private static int count(LatticeWorld w, int k, int cx, int cy, int cz) {
        int n = 0;
        for (int x = cx - 18; x <= cx + 18; x++)
            for (int z = cz - 18; z <= cz + 18; z++)
                for (int y = cy - 2; y <= cy + 8; y++) {
                    LatticeOctree.Info<BlockState> info = w.classify(k, x, y, z);
                    if (info.kind() == LatticeOctree.Kind.REAL && info.state().is(Blocks.NETHER_PORTAL)) n++;
                }
        return n;
    }
}
