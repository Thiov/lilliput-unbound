package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.frame.TestDrive;
import gulliverblocks.lattice.LatticeGeometry;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * P3 self-test: the Scale Equivalence Harness for bodies (DESIGN.md 21.3).
 * Every scenario is built twice: at lattice 0 in region A, and through the
 * octree at lattice k in region B, placed so that B's frame coordinates are
 * A's world coordinates. A scripted pig of size 1 runs in A and one of size
 * 2^k in B with the same inputs; every tick, B's frame position must equal
 * A's position bit for bit, B's velocity divided by 2^k A's velocity, and
 * the ground, collision and fluid flags must agree.
 */
public final class SelfTestP3 implements SelfTestPart {
    private static final int X0 = SelfTestPart.origin(1), Z0 = SelfTestPart.origin(1);
    private static final int[] LATTICES = {-1, -2, -3, 1, 2};
    /** "ice": region B has no lattice content; the body walks on world ice seen from its frame as covers (fine) or split cells (coarse). */
    private static final String[] SCENARIOS = {"walk", "fall", "step", "swim", "bubble", "ice", "jump", "ladder", "cobweb", "slime",
            "soul sand", "honey", "powder snow", "dive", "magma"};
    /** Built at tick 1 (after the main test's tick-0 checks of an empty 1/8 tile), compared from START + 1 on. */
    private static final int BUILD = 1, START = 41, TICKS = 60, WALK = 30;

    /**
     * Open water gets a roof (P3 gaps): under the sky it freezes at random
     * where the biome is cold at the region's height, in one region of a
     * pair only, and the bodies would meet ice there.
     */
    private static final int ROOF = 7;

    private final List<Pair> pairs = new ArrayList<>();
    /** Non-living bodies and server players (P3 gaps), in the same area. */
    private final SelfTestP3Gaps gaps = new SelfTestP3Gaps();
    /** Projectiles, TNT, anvils, plates and rails, steered vehicles, lattice portals (P3 rest), in the same area. */
    private final SelfTestP3Rest rest = new SelfTestP3Rest();

    @Override
    public String name() {
        return "P3 bodies";
    }

    /** A world y for region A of lattice k: B (at A x 2^k, through the y offset) must lie in the world and above the terrain. */
    static int baseY(int k) {
        return switch (k) {
            case 1 -> 140;
            case 2 -> 120;
            case -1, -2 -> 300;
            default -> 152; // (152 + 1024) / 8 is a whole world block: the "ice" scenario's world floor ends exactly at frame y 152
        };
    }

    private record Cell(int dx, int dy, int dz, BlockState state) {}

    private static List<Cell> template(int s) {
        List<Cell> c = new ArrayList<>();
        BlockState stone = Blocks.STONE.defaultBlockState();
        switch (s) {
            case 0, 1 -> {
                for (int x = 0; x < 12; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, -1, z, stone));
            }
            case 5 -> {
                for (int x = 0; x < 12; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, -1, z, Blocks.ICE.defaultBlockState()));
            }
            case 2 -> {
                for (int x = 0; x < 12; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, -1, z, stone));
                BlockState slab = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
                for (int x = 3; x < 12; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, 0, z, slab));
            }
            case 3 -> {
                for (int x = 0; x < 7; x++) for (int z = 0; z < 4; z++) {
                    c.add(new Cell(x, -1, z, stone));
                    for (int y = 0; y < 4; y++) {
                        boolean wall = x == 0 || x == 6 || z == 0 || z == 3;
                        c.add(new Cell(x, y, z, wall ? stone : Blocks.WATER.defaultBlockState()));
                    }
                    c.add(new Cell(x, ROOF, z, stone));
                }
            }
            case 6 -> floor(c, 12, stone);
            case 7 -> {
                floor(c, 6, stone);
                BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
                for (int y = 0; y < 6; y++) for (int z = 0; z < 4; z++) c.add(new Cell(3, y, z, stone));
                for (int y = 0; y < 6; y++) for (int z = 0; z < 4; z++) c.add(new Cell(2, y, z, ladder));
            }
            case 8 -> {
                floor(c, 12, stone);
                for (int x = 3; x < 6; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, 0, z, Blocks.COBWEB.defaultBlockState()));
            }
            case 9 -> floor(c, 4, Blocks.SLIME_BLOCK.defaultBlockState());
            case 10 -> floor(c, 12, Blocks.SOUL_SAND.defaultBlockState());
            case 11 -> floor(c, 12, Blocks.HONEY_BLOCK.defaultBlockState());
            case 13 -> {
                // a 4-deep basin: the body sinks and its air runs out (drowning timer)
                for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
                    c.add(new Cell(x, -1, z, stone));
                    for (int y = 0; y < 5; y++) {
                        boolean wall = x == 0 || x == 3 || z == 0 || z == 3;
                        c.add(new Cell(x, y, z, wall ? stone : Blocks.WATER.defaultBlockState()));
                    }
                    c.add(new Cell(x, ROOF, z, stone));
                }
            }
            case 14 -> floor(c, 12, Blocks.MAGMA_BLOCK.defaultBlockState());
            case 12 -> {
                floor(c, 12, stone);
                for (int x = 3; x < 7; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, 0, z, Blocks.POWDER_SNOW.defaultBlockState()));
            }
            default -> {
                for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                    boolean mid = x == 1 && z == 1;
                    c.add(new Cell(x, -1, z, mid ? Blocks.SOUL_SAND.defaultBlockState() : stone));
                    for (int y = 0; y < 5; y++) {
                        if (!mid) c.add(new Cell(x, y, z, stone));
                        else if (y < 4) c.add(new Cell(x, y, z, Blocks.BUBBLE_COLUMN.defaultBlockState().setValue(BubbleColumnBlock.DRAG_DOWN, false)));
                    }
                }
            }
        }
        return c;
    }

    private static void floor(List<Cell> c, int length, BlockState state) {
        for (int x = 0; x < length; x++) for (int z = 0; z < 4; z++) c.add(new Cell(x, -1, z, state));
    }

    /** Where the body starts, relative to the region's corner (frame units). */
    private static Vec3 start(int s) {
        return switch (s) {
            case 1 -> new Vec3(2.5D, 3.0D, 1.5D);
            case 9 -> new Vec3(1.5D, 3.0D, 1.5D);
            case 3 -> new Vec3(1.5D, 0.0D, 1.5D);
            case 13 -> new Vec3(1.5D, 2.0D, 1.5D);
            case 4 -> new Vec3(1.5D, 0.0D, 1.5D);
            default -> new Vec3(0.5D, 0.0D, 1.5D);
        };
    }

    /** One scenario at one lattice: the two bodies and what has been seen so far. */
    private static final class Pair {
        final int k, s, ax, ay, az;
        Pig a, b;
        int same;
        String mismatch;
        double maxX = -1e9, maxY = -1e9, endY, slide;
        boolean wet, landed, bounced, powder, framed = true;
        int air = Integer.MAX_VALUE;
        float hurt;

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

    // ------------------------------------------------------------------ phase 1

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == BUILD) build(world, w);
        else if (tick == START) spawn(world, w);
        else if (tick > START && tick <= START + TICKS) compare(w);
        else if (tick == START + TICKS + 1) finish(world, w);
        gaps.place(server, world, w, tick);
        rest.place(server, world, w, tick);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        rest.verify(server, world, w, tick);
    }

    static int offX(int k) {
        return k < 0 ? LatticeLevel.HALF : 0;
    }

    /** Absolute lattice y of region A's y 0 in region B: the level's y offset plus {@link #shift}. */
    static int offY(LatticeWorld w, int k) {
        LatticeGeometry g = w.geometry(k);
        return (g == null ? 0 : g.yOffset()) + shift(k);
    }

    /**
     * B's frame y minus A's y. 0 where the lattice holds A's heights with B
     * above the terrain; else a shift that keeps the frame y in A's binade
     * (so rounding is the same and positions stay bit-comparable, D49).
     */
    static int shift(int k) {
        return switch (k) {
            case -2 -> 200; // frame y ~500, world y ~125 instead of ~75
            case 2 -> -50; // frame y ~70 (the 4x level ends at 80), world y ~280
            default -> 0;
        };
    }

    /** World box of a region-B frame box. */
    static AABB worldBox(LatticeWorld w, int k, double x0, double y0, double z0, double x1, double y1, double z1) {
        int ox = offX(k), oy = offY(w, k);
        return new AABB(Math.scalb(x0 + ox, k), Math.scalb(y0 + oy, k), Math.scalb(z0 + ox, k),
                Math.scalb(x1 + ox, k), Math.scalb(y1 + oy, k), Math.scalb(z1 + ox, k));
    }

    private void build(ServerLevel world, LatticeWorld w) {
        boolean placed = true;
        for (int li = 0; li < LATTICES.length; li++) {
            int k = LATTICES[li];
            for (int s = 0; s < SCENARIOS.length; s++) {
                int ax = X0 + 16 * s, ay = baseY(k), az = Z0 + 16 * li;
                Pair p = new Pair(k, s, ax, ay, az);
                pairs.add(p);
                SelfTest.forceArea(world, ax - 2, az - 2, ax + 14, az + 6, true);
                clear(world, new AABB(ax - 2, ay - 2, az - 2, ax + 14, ay + 8, az + 6));
                AABB b = worldBox(w, k, ax - 2, ay - 2, az - 2, ax + 14, ay + 8, az + 6);
                SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), true);
                clear(world, b);
            }
        }
        for (Pair p : pairs) {
            int ox = offX(p.k), oy = offY(w, p.k);
            if (p.s == 5) {
                // B's floor is real world ice under the frame floor: its top layer of world blocks ends at frame y = ay
                AABB f = worldBox(w, p.k, p.ax, p.ay - 1, p.az, p.ax + 12, p.ay, p.az + 4);
                int y = (int) Math.ceil(f.maxY) - 1;
                for (int x = (int) Math.floor(f.minX); x < Math.ceil(f.maxX); x++)
                    for (int z = (int) Math.floor(f.minZ); z < Math.ceil(f.maxZ); z++)
                        world.setBlock(new BlockPos(x, y, z), Blocks.ICE.defaultBlockState(), Block.UPDATE_ALL);
            }
            for (Cell c : template(p.s)) {
                world.setBlock(new BlockPos(p.ax + c.dx, p.ay + c.dy, p.az + c.dz), c.state, Block.UPDATE_ALL);
                if (p.s == 5) continue;
                String err = w.place(p.k, p.ax + c.dx + ox, p.ay + c.dy + oy, p.az + c.dz + ox, c.state, false);
                if (err != null) {
                    placed = false;
                    SelfTest.check(false, "P3 " + p.name() + ": lattice placement refused (" + err + ")");
                }
            }
        }
        // a world sculk sensor beside the 2x walker's path: it can only hear the framed body if its steps reach the world
        Pair walker = pair(1, 0);
        if (walker != null) world.setBlock(sensorPos(walker), Blocks.SCULK_SENSOR.defaultBlockState(), Block.UPDATE_ALL);
        SelfTest.settle(w);
        SelfTest.check(placed, "P3: every scenario is built in the world and through the octree at lattices -1, -2, -3, 1 and 2");
    }

    static void clear(ServerLevel world, AABB box) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = (int) Math.floor(box.minX); x < Math.ceil(box.maxX); x++)
            for (int y = (int) Math.floor(box.minY); y < Math.ceil(box.maxY); y++)
                for (int z = (int) Math.floor(box.minZ); z < Math.ceil(box.maxZ); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!world.getBlockState(pos).isAir()) world.setBlock(pos, air, Block.UPDATE_CLIENTS);
                }
    }

    private void spawn(ServerLevel world, LatticeWorld w) {
        for (Pair p : pairs) {
            Vec3 at = start(p.s).add(p.ax, p.ay, p.az);
            p.a = pig(world, at, null);
            int ox = offX(p.k), oy = offY(w, p.k);
            Vec3 bw = new Vec3(Math.scalb(at.x + ox, p.k), Math.scalb(at.y + oy, p.k), Math.scalb(at.z + ox, p.k));
            p.b = pig(world, bw, Math.scalb(1.0D, p.k));
            // the falling 2x and 1/2 bodies take real damage: the fall is measured in the frame, charged in the world (D47)
            if (p.s == 1 && Math.abs(p.k) == 1) p.b.setPermanentlyInvulnerable(false);
            // on magma both bodies take the block's damage: in the frame it is deferred, and lands in the same tick
            if (p.s == 14) {
                p.a.setPermanentlyInvulnerable(false);
                p.b.setPermanentlyInvulnerable(false);
            }
            int s = p.s;
            for (Pig pig : new Pig[]{p.a, p.b}) TestDrive.set(pig, e -> drive(e, s));
        }
        boolean big = true;
        for (Pair p : pairs) big &= Math.abs(p.b.getBbWidth() - p.a.getBbWidth() * Math.scalb(1.0F, p.k)) < 1e-6;
        SelfTest.check(big, "P3: test bodies have real dimensions (width x 2^k)");
    }

    private static Pig pig(ServerLevel world, Vec3 at, Double size) {
        Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        if (size != null) Bodies.setTestSize(pig, size);
        pig.refreshDimensions();
        pig.snapTo(at.x, at.y, at.z, -90.0F, 0.0F);
        pig.setYHeadRot(-90.0F);
        pig.setYBodyRot(-90.0F);
        pig.setDeltaMovement(Vec3.ZERO);
        pig.setPersistenceRequired();
        pig.setSilent(true);
        pig.setPermanentlyInvulnerable(true);
        pig.getGoalSelector().removeAllGoals(g -> true);
        world.addFreshEntity(pig);
        return pig;
    }

    /** The recorded inputs: walking scenarios walk east for WALK ticks, then stand; swimming ones also hold jump. */
    private static void drive(net.minecraft.world.entity.LivingEntity e, int s) {
        boolean walk = s != 1 && s != 4 && s != 9 && s != 13 && e.tickCount < WALK;
        if (e instanceof Mob m) m.setSpeed(walk ? 0.1F : 0.0F);
        e.zza = walk ? 1.0F : 0.0F;
        e.xxa = 0.0F;
        e.setJumping(s == 3 || ((s == 6 || s == 11) && e.tickCount < WALK));
        e.setYRot(-90.0F);
        e.setYHeadRot(-90.0F);
        e.setYBodyRot(-90.0F);
    }

    private void compare(LatticeWorld w) {
        for (Pair p : pairs) {
            if (p.mismatch != null || p.a.isRemoved() || p.b.isRemoved()) {
                if (p.mismatch == null) p.mismatch = "a body was removed";
                continue;
            }
            ScaleFrame.State st = ScaleFrame.state(p.b);
            if (st == null || st.lattice() != p.k || st.frameLevel() == null || st.frameLevel().lattice() != p.k) {
                p.framed = false;
                p.mismatch = "the size-2^k body is not in lattice " + p.k + "'s frame (" + (st == null ? "no frame" : st.lattice()) + ")";
                continue;
            }
            Vec3 pa = p.a.position().add(0.0D, shift(p.k), 0.0D), fb = st.framePosition();
            Vec3 va = p.a.getDeltaMovement(), vb = p.b.getDeltaMovement().scale(Math.scalb(1.0D, -p.k));
            LatticeLevel l = st.frameLevel();
            Vec3 wb = p.b.position(), wexp = ScaleFrame.toWorld(l, pa);
            String m = null;
            if (!bits(pa, fb)) m = "position " + pa + " vs frame " + fb;
            else if (!bits(va, vb)) m = "velocity " + va + " vs " + vb;
            else if (Math.abs(wb.x - wexp.x) > Math.ulp(wexp.x) || Math.abs(wb.y - wexp.y) > Math.ulp(wexp.y) || Math.abs(wb.z - wexp.z) > Math.ulp(wexp.z))
                m = "world position " + wb + " vs " + wexp;
            else if (p.a.onGround() != p.b.onGround()) m = "onGround " + p.a.onGround() + " vs " + p.b.onGround();
            else if (p.a.horizontalCollision != p.b.horizontalCollision) m = "horizontalCollision";
            else if (p.a.verticalCollision != p.b.verticalCollision) m = "verticalCollision";
            else if (p.a.isInWater() != p.b.isInWater()) m = "isInWater " + p.a.isInWater() + " vs " + p.b.isInWater();
            else if (p.a.isUnderWater() != p.b.isUnderWater()) m = "eyes in water";
            else if (p.a.getAirSupply() != p.b.getAirSupply()) m = "air " + p.a.getAirSupply() + " vs " + p.b.getAirSupply();
            else if (p.s == 14 && p.a.getHealth() != p.b.getHealth()) m = "health " + p.a.getHealth() + " vs " + p.b.getHealth();
            else if (Double.compare(p.a.fallDistance, Math.scalb(p.b.fallDistance, -p.k)) != 0)
                m = "fallDistance " + p.a.fallDistance + " vs " + Math.scalb(p.b.fallDistance, -p.k);
            if (m != null) {
                p.mismatch = "tick " + p.same + ": " + m;
                continue;
            }
            p.same++;
            p.maxX = Math.max(p.maxX, pa.x - p.ax);
            p.maxY = Math.max(p.maxY, pa.y - shift(p.k) - p.ay);
            p.endY = pa.y - shift(p.k) - p.ay;
            p.wet |= p.a.isInWater();
            p.bounced |= p.a.tickCount > 5 && va.y > 0.1D;
            p.powder |= p.a.isInPowderSnow;
            p.air = Math.min(p.air, p.a.getAirSupply());
            p.hurt = p.a.getMaxHealth() - p.a.getHealth();
            p.landed = p.a.onGround();
            if (p.a.tickCount == WALK + 8) p.slide = va.x;
        }
    }

    static boolean bits(Vec3 a, Vec3 b) {
        return Double.doubleToRawLongBits(a.x) == Double.doubleToRawLongBits(b.x)
                && Double.doubleToRawLongBits(a.y) == Double.doubleToRawLongBits(b.y)
                && Double.doubleToRawLongBits(a.z) == Double.doubleToRawLongBits(b.z);
    }

    private void finish(ServerLevel world, LatticeWorld w) {
        for (Pair p : pairs) {
            SelfTest.check(p.mismatch == null && p.same == TICKS, "P3 " + p.name() + ": the size-2^k body moves bit-identically to size 1 in its frame for "
                    + p.same + "/" + TICKS + " ticks" + (p.mismatch == null ? "" : " (first mismatch at " + p.mismatch + ")"));
            String what = switch (p.s) {
                case 0 -> p.maxX > 1.5D ? null : "walked only " + p.maxX;
                case 1 -> p.landed && p.endY == 0.0D ? null : "didn't land on the floor (" + p.endY + ")";
                case 2 -> p.landed && p.endY == 0.5D ? null : "didn't step up onto the slab (" + p.endY + ")";
                case 3 -> p.wet ? null : "never in water";
                case 4 -> p.maxY > 1.0D ? null : "the bubble column didn't lift it (" + p.maxY + ")";
                case 5 -> p.landed && p.endY == 0.0D && p.slide > 0.05D && slid(p.k) < 0.01D ? null
                        : "didn't slide on the ice (x velocity 8 ticks after stopping " + p.slide + ", on stone " + slid(p.k) + ", y " + p.endY + ")";
                case 6 -> p.maxY > 1.0D ? null : "didn't jump (" + p.maxY + ")";
                case 7 -> p.maxY > 2.0D ? null : "didn't climb the ladder (" + p.maxY + ")";
                case 8 -> p.maxX < walked(p.k) - 2.0D ? null : "the cobweb didn't hold it (" + p.maxX + " vs " + walked(p.k) + ")";
                case 9 -> p.bounced ? null : "didn't bounce on the slime";
                case 10, 11 -> p.maxX < 0.7D * walked(p.k) && (p.s == 10 || p.maxY < 0.5D) ? null
                        : "the surface didn't slow it (" + p.maxX + " vs " + walked(p.k) + ", jump " + p.maxY + ")";
                case 12 -> p.powder ? null : "never in powder snow";
                case 13 -> p.air < p.a.getMaxAirSupply() - 40 ? null : "its air didn't run down (" + p.air + ")";
                default -> p.hurt > 0.0F ? null : "the magma didn't burn it";
            };
            SelfTest.check(what == null, "P3 " + p.name() + ": the scenario happened" + (what == null ? "" : " - " + what));
        }
        fallDamage();
        Pair walker = pair(1, 0);
        if (walker != null && world.getBlockEntity(sensorPos(walker)) instanceof SculkSensorBlockEntity sensor)
            SelfTest.check(sensor.getLastVibrationFrequency() > 0, "P3: a world sculk sensor hears the 2x body's steps made in its frame (frequency "
                    + sensor.getLastVibrationFrequency() + ")");
        else SelfTest.check(false, "P3: the sculk sensor beside the 2x walker is missing");
        entityWindow();
        deferral();
        hysteresis();
        for (Pair p : pairs) {
            for (Pig pig : new Pig[]{p.a, p.b}) {
                if (pig == null) continue;
                TestDrive.set(pig, null);
                Bodies.setTestSize(pig, null);
                pig.discard();
            }
            SelfTest.forceArea(world, p.ax - 2, p.az - 2, p.ax + 14, p.az + 6, false);
            AABB b = worldBox(w, p.k, p.ax - 2, p.ay - 2, p.az - 2, p.ax + 14, p.ay + 8, p.az + 6);
            SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), false);
        }
    }

    private @org.jspecify.annotations.Nullable Pair pair(int k, int s) {
        for (Pair p : pairs) if (p.k == k && p.s == s) return p;
        return null;
    }

    /** 6 world blocks beside the 2x walker's path, level with its feet. */
    private static BlockPos sensorPos(Pair p) {
        return new BlockPos(2 * p.ax + 6, 2 * p.ay, 2 * p.az - 3);
    }

    private double walked(int k) {
        for (Pair p : pairs) if (p.k == k && p.s == 0) return p.maxX;
        return 0.0D;
    }

    /** How fast the stone walker still moves 8 ticks after it stopped walking. */
    private double slid(int k) {
        for (Pair p : pairs) if (p.k == k && p.s == 0) return p.slide;
        return 1.0D;
    }

    /** From inside a frame, entity queries of the lattice see the world's bodies by their world boxes and the framed body by its frame box. */
    private void entityWindow() {
        Pair p = pairs.get(0);
        Pair other = pairs.get(1);
        if (!ScaleFrame.enter(p.b)) {
            SelfTest.check(false, "P3: the Entity Window test body can't enter its frame");
            return;
        }
        boolean self, near, far;
        try {
            AABB box = p.b.getBoundingBox().inflate(0.5D);
            List<Pig> seen = p.b.level().getEntitiesOfClass(Pig.class, box);
            self = seen.contains(p.b);
            far = !seen.contains(other.b) && !seen.contains(p.a);
            // the frame box around the walk scenario's world pig A: mapped, it is far away; mapping A's box into the frame finds it
            AABB around = gulliverblocks.frame.EntityWindow.toFrame(ScaleFrame.state(p.b).frameLevel(), p.a.getBoundingBox());
            List<Pig> atA = p.b.level().getEntitiesOfClass(Pig.class, around);
            near = atA.contains(p.a) && !atA.contains(p.b);
        } finally {
            ScaleFrame.exit(p.b);
        }
        SelfTest.check(self && near && far, "P3: the Entity Window maps lattice queries to the world (self " + self + ", world body " + near + ", nothing else " + far + ")");
    }

    /**
     * A 3-block fall in the frame is a 6-block fall in the world for the 2x
     * body (vanilla charges 6 - 3 = 3) and a 1.5-block fall for the 1/2 body
     * (nothing); both land on the same frame trajectory as the size-1 body.
     */
    private void fallDamage() {
        float big = -1, small = -1;
        for (Pair p : pairs) {
            if (p.s != 1) continue;
            if (p.k == 1) big = p.b.getMaxHealth() - p.b.getHealth();
            if (p.k == -1) small = p.b.getMaxHealth() - p.b.getHealth();
        }
        SelfTest.check(big == 3.0F && small == 0.0F, "P3: fall damage is the world's: a 2x body falling 3 frame blocks takes 3, a 1/2 body nothing ("
                + big + ", " + small + ")");
    }

    /** Frame selection changes lattice only when log2(size) passes the midpoint by 0.05 (DESIGN.md 7.2). */
    private void hysteresis() {
        Pig b = null;
        for (Pair p : pairs) if (p.k == 1 && p.s == 0) b = p.b;
        if (b == null) return;
        double[] logs = {0.54D, 0.44D, 0.54D, 0.56D};
        int[] expect = {1, 0, 0, 1};
        StringBuilder got = new StringBuilder();
        boolean ok = true;
        for (int i = 0; i < logs.length; i++) {
            Bodies.setTestSize(b, Math.pow(2.0D, logs[i]));
            if (ScaleFrame.enter(b)) ScaleFrame.exit(b);
            ScaleFrame.State st = ScaleFrame.state(b);
            int k = st == null ? 0 : st.lattice();
            got.append(i == 0 ? "" : ", ").append(k);
            ok &= k == expect[i];
        }
        SelfTest.check(ok, "P3: frame selection hysteresis, log2 size 0.54 / 0.44 / 0.54 / 0.56 from lattice 1 gives 1, 0, 0, 1 (" + got + ")");
    }

    /** Damage taken inside a frame is applied after it, in the world. */
    private void deferral() {
        Pig b = pairs.get(0).b;
        b.setPermanentlyInvulnerable(false);
        float before = b.getHealth();
        boolean inside;
        if (!ScaleFrame.enter(b)) {
            SelfTest.check(false, "P3: the deferral test body can't enter its frame");
            return;
        }
        try {
            b.hurtServer((ServerLevel) b.level(), b.damageSources().generic(), 2.0F);
            inside = b.getHealth() == before;
        } finally {
            ScaleFrame.exit(b);
        }
        SelfTest.check(inside && b.getHealth() == before - 2.0F, "P3: damage inside a frame is deferred and applied after it (health "
                + before + " -> " + b.getHealth() + ", unchanged inside " + inside + ")");
    }
}
