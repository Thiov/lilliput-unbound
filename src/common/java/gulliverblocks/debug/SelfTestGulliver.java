package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.GulliverFrames;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.frame.TestDrive;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Round 4, Gulliver's ScaleFrame API (docs/status/R4-gulliver.md, D230-D239):
 * only with Gulliver on the runtime (scripts/selftest.sh with
 * GB_SELFTEST_GULLIVER_JAR); without it this part checks nothing.
 *
 * The P3 harness with real Gulliver bodies: a pig of size 1 runs in region
 * A, a pig resized through Gulliver to 2^k in lattice k's region B, with the
 * same inputs. B must be framed during its tick, Gulliver must see the
 * residual size 1 there, and B's frame position and velocity must equal A's
 * bit for bit. Body rules stay Gulliver's: the 2x body's fall is charged by
 * Gulliver's fall damage rule for size 2 at the world distance.
 */
public final class SelfTestGulliver implements SelfTestPart {
    private static final int X0 = SelfTestPart.origin(13), Z0 = SelfTestPart.origin(13);
    private static final int[] LATTICES = {-3, 1};
    private static final String[] SCENARIOS = {"walk", "fall", "jump", "swim"};
    private static final int WALK = 0, FALL = 1, JUMP = 2, SWIM = 3;
    private static final int BUILD = 2, START = 42, TICKS = 60, WALK_TICKS = 30;
    /** A roof over every region: rain is a body matter for Gulliver's tinies and falls on one region of a pair only. */
    private static final int ROOF = 8;
    /** The fall, in frame blocks: 8 world blocks for the 2x body. */
    private static final double DROP = 4.0D;

    private final List<Pair> pairs = new ArrayList<>();
    private final boolean gulliver = Services.platform().isModLoaded("gulliver");
    private Pig control;
    private float controlLoss = -1.0F;

    private static final class Pair {
        final int k, s, ax, ay, az;
        Pig a, b;
        int same, framedTicks, residualTicks, driven;
        String mismatch;
        double maxX = -1e9, maxY = -1e9, endY;
        boolean wet, landed;
        float health0 = -1.0F;

        Pair(int k, int s, int ax, int ay, int az) {
            this.k = k;
            this.s = s;
            this.ax = ax;
            this.ay = ay;
            this.az = az;
        }

        String name() {
            return SCENARIOS[s] + " at Gulliver size 2^" + k;
        }
    }

    @Override
    public String name() {
        return "R4 Gulliver";
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (!gulliver) return;
        if (tick == BUILD) build(world, w);
        else if (tick == START) spawn(world, w);
        else if (tick > START && tick <= START + TICKS) compare(w);
        else if (tick == START + TICKS + 1) finish(world, w);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }

    private record Cell(int dx, int dy, int dz, BlockState state) {}

    private static List<Cell> template(int s) {
        List<Cell> c = new ArrayList<>();
        BlockState stone = Blocks.STONE.defaultBlockState();
        int length = s == SWIM ? 7 : 12;
        for (int x = 0; x < length; x++) for (int z = 0; z < 4; z++) {
            c.add(new Cell(x, -1, z, stone));
            c.add(new Cell(x, ROOF, z, stone));
            if (s != SWIM) continue;
            for (int y = 0; y < 4; y++) {
                boolean wall = x == 0 || x == 6 || z == 0 || z == 3;
                c.add(new Cell(x, y, z, wall ? stone : Blocks.WATER.defaultBlockState()));
            }
        }
        return c;
    }

    private static Vec3 start(int s) {
        return switch (s) {
            case FALL -> new Vec3(2.5D, DROP, 1.5D);
            case SWIM -> new Vec3(1.5D, 0.0D, 1.5D);
            default -> new Vec3(0.5D, 0.0D, 1.5D);
        };
    }

    private void build(ServerLevel world, LatticeWorld w) {
        SelfTest.check(GulliverFrames.installed(), "R4 Gulliver: the Scale Frame provider is installed into Gulliver (gulliver.api.ScaleFrame)");
        boolean placed = true;
        for (int li = 0; li < LATTICES.length; li++) {
            int k = LATTICES[li];
            for (int s = 0; s < SCENARIOS.length; s++) {
                int ax = X0 + 16 * s, ay = SelfTestP3.baseY(k), az = Z0 + 16 * li;
                Pair p = new Pair(k, s, ax, ay, az);
                pairs.add(p);
                SelfTest.forceArea(world, ax - 2, az - 2, ax + 14, az + 6, true);
                SelfTestP3.clear(world, new AABB(ax - 2, ay - 2, az - 2, ax + 14, ay + ROOF + 1, az + 6));
                AABB b = SelfTestP3.worldBox(w, k, ax - 2, ay - 2, az - 2, ax + 14, ay + ROOF + 1, az + 6);
                SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), true);
                SelfTestP3.clear(world, b);
            }
        }
        for (Pair p : pairs) {
            int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
            for (Cell c : template(p.s)) {
                world.setBlock(new BlockPos(p.ax + c.dx, p.ay + c.dy, p.az + c.dz), c.state, Block.UPDATE_ALL);
                String err = w.place(p.k, p.ax + c.dx + ox, p.ay + c.dy + oy, p.az + c.dz + ox, c.state, false);
                if (err != null) {
                    placed = false;
                    SelfTest.check(false, "R4 Gulliver " + p.name() + ": lattice placement refused (" + err + ")");
                }
            }
        }
        SelfTest.settle(w);
        SelfTest.check(placed, "R4 Gulliver: every scenario is built in the world and through the octree at lattices -3 and 1");
    }

    private void spawn(ServerLevel world, LatticeWorld w) {
        boolean sized = true, dims = true;
        for (Pair p : pairs) {
            Vec3 at = start(p.s).add(p.ax, p.ay, p.az);
            p.a = pig(world, at);
            int ox = SelfTestP3.offX(p.k), oy = SelfTestP3.offY(w, p.k);
            Vec3 bw = new Vec3(Math.scalb(at.x + ox, p.k), Math.scalb(at.y + oy, p.k), Math.scalb(at.z + ox, p.k));
            p.b = pig(world, bw);
            float size = (float) Math.scalb(1.0D, p.k);
            sized &= gb$r4gResize(p.b, size) && Bodies.external(p.b) == size && Bodies.size(p.b) == size && Bodies.testSize(p.b) == null;
            p.b.snapTo(bw.x, bw.y, bw.z, -90.0F, 0.0F);
            p.b.setDeltaMovement(Vec3.ZERO);
            dims &= Math.abs(p.b.getBbWidth() - p.a.getBbWidth() * size) < 1e-6 && Math.abs(p.b.getBbHeight() - p.a.getBbHeight() * size) < 1e-6;
            // the falling bodies take real damage: measured in the frame, charged in the world (D47) by Gulliver's rule
            if (p.s == FALL) p.b.setPermanentlyInvulnerable(false);
            p.b.setHealth(p.b.getMaxHealth());
            p.health0 = p.b.getHealth();
            int s = p.s;
            TestDrive.set(p.a, e -> drive(e, s));
            TestDrive.set(p.b, e -> {
                drive(e, s);
                p.driven++;
                // the driver runs inside the body's physics: the frame must be active there, and Gulliver sees the rest
                ScaleFrame.State st = ScaleFrame.activeFrame(e);
                if (st != null && st.lattice() == p.k && GulliverFrames.frameScale(e) == size) p.framedTicks++;
                if (gb$r4gResidual(e) == 1.0F) p.residualTicks++;
            });
        }
        SelfTest.check(sized, "R4 Gulliver: bodies are resized through Gulliver (IResizeableLiving.setBaseSize), without a test size");
        SelfTest.check(dims, "R4 Gulliver: Gulliver bodies have Gulliver's dimensions in the world (x 2^k)");
        // the control: a 2x Gulliver body that never falls; Gulliver's fall rule is asked directly, outside any frame
        Pair fall = pair(1, FALL);
        if (fall != null) {
            control = pig(world, new Vec3(fall.b.getX() + 6.0D, fall.b.getY() - Math.scalb(DROP, 1), fall.b.getZ()));
            gb$r4gResize(control, 2.0F);
            control.setPermanentlyInvulnerable(false);
            control.setNoGravity(true);
            control.setHealth(control.getMaxHealth());
        }
    }

    private Pair pair(int k, int s) {
        for (Pair p : pairs) if (p.k == k && p.s == s) return p;
        return null;
    }

    private static Pig pig(ServerLevel world, Vec3 at) {
        Pig pig = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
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

    private static void drive(LivingEntity e, int s) {
        boolean walk = (s == WALK || s == JUMP || s == SWIM) && e.tickCount < WALK_TICKS;
        if (e instanceof Mob m) m.setSpeed(walk ? 0.1F : 0.0F);
        e.zza = walk ? 1.0F : 0.0F;
        e.xxa = 0.0F;
        e.setJumping(s == SWIM || (s == JUMP && e.tickCount < WALK_TICKS));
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
                p.mismatch = "the Gulliver body is not in lattice " + p.k + "'s frame (" + (st == null ? "no frame" : st.lattice()) + ")";
                continue;
            }
            int shift = SelfTestP3.shift(p.k);
            Vec3 pa = p.a.position().add(0.0D, shift, 0.0D), fb = st.framePosition();
            Vec3 va = p.a.getDeltaMovement(), vb = p.b.getDeltaMovement().scale(Math.scalb(1.0D, -p.k));
            LatticeLevel l = st.frameLevel();
            Vec3 wb = p.b.position(), wexp = ScaleFrame.toWorld(l, pa);
            String m = null;
            if (!SelfTestP3.bits(pa, fb)) m = "position " + pa + " vs frame " + fb;
            else if (!SelfTestP3.bits(va, vb)) m = "velocity " + va + " vs " + vb;
            else if (Math.abs(wb.x - wexp.x) > Math.ulp(wexp.x) || Math.abs(wb.y - wexp.y) > Math.ulp(wexp.y) || Math.abs(wb.z - wexp.z) > Math.ulp(wexp.z))
                m = "world position " + wb + " vs " + wexp;
            else if (p.a.onGround() != p.b.onGround()) m = "onGround " + p.a.onGround() + " vs " + p.b.onGround();
            else if (p.a.horizontalCollision != p.b.horizontalCollision) m = "horizontalCollision";
            else if (p.a.verticalCollision != p.b.verticalCollision) m = "verticalCollision";
            else if (p.a.isInWater() != p.b.isInWater()) m = "isInWater " + p.a.isInWater() + " vs " + p.b.isInWater();
            else if (p.a.isUnderWater() != p.b.isUnderWater()) m = "eyes in water";
            else if (Double.compare(p.a.fallDistance, Math.scalb(p.b.fallDistance, -p.k)) != 0)
                m = "fallDistance " + p.a.fallDistance + " vs " + Math.scalb(p.b.fallDistance, -p.k);
            // (not the air supply: Gulliver's lung size is a body rule and follows the real size)
            if (m != null) {
                p.mismatch = "tick " + p.same + ": " + m;
                continue;
            }
            p.same++;
            p.maxX = Math.max(p.maxX, pa.x - p.ax);
            p.maxY = Math.max(p.maxY, pa.y - shift - p.ay);
            p.endY = pa.y - shift - p.ay;
            p.wet |= p.a.isInWater();
            p.landed = p.a.onGround();
        }
    }

    private void finish(ServerLevel world, LatticeWorld w) {
        for (Pair p : pairs) {
            SelfTest.check(p.driven >= TICKS && p.framedTicks == p.driven,
                    "R4 Gulliver " + p.name() + ": the body's Scale Frame is active during its tick (" + p.framedTicks + "/" + p.driven + " ticks)");
            SelfTest.check(p.driven >= TICKS && p.residualTicks == p.driven,
                    "R4 Gulliver " + p.name() + ": Gulliver's residual size is 1 inside the frame (" + p.residualTicks + "/" + p.driven
                            + " ticks) and the real size outside (" + gb$r4gResidual(p.b) + ")"
                            + (gb$r4gResidual(p.b) == (float) Math.scalb(1.0D, p.k) ? "" : " - WRONG outside"));
            SelfTest.check(p.mismatch == null && p.same == TICKS, "R4 Gulliver " + p.name() + ": the Gulliver body moves bit-identically to size 1 in its frame for "
                    + p.same + "/" + TICKS + " ticks" + (p.mismatch == null ? "" : " (first mismatch at " + p.mismatch + ")"));
            String what = switch (p.s) {
                case WALK -> p.maxX > 1.5D ? null : "walked only " + p.maxX;
                case FALL -> p.landed && p.endY == 0.0D ? null : "didn't land on the floor (" + p.endY + ")";
                case JUMP -> p.maxY > 1.0D ? null : "didn't jump (" + p.maxY + ")";
                default -> p.wet ? null : "never in water";
            };
            SelfTest.check(what == null, "R4 Gulliver " + p.name() + ": the scenario happened" + (what == null ? "" : " - " + what));
        }
        fallDamage();
        for (Pair p : pairs) {
            for (Pig pig : new Pig[]{p.a, p.b}) {
                if (pig == null) continue;
                TestDrive.set(pig, null);
                pig.discard();
            }
            SelfTest.forceArea(world, p.ax - 2, p.az - 2, p.ax + 14, p.az + 6, false);
            AABB b = SelfTestP3.worldBox(w, p.k, p.ax - 2, p.ay - 2, p.az - 2, p.ax + 14, p.ay + ROOF + 1, p.az + 6);
            SelfTest.forceArea(world, (int) Math.floor(b.minX), (int) Math.floor(b.minZ), (int) Math.floor(b.maxX), (int) Math.floor(b.maxZ), false);
        }
        if (control != null) control.discard();
    }

    /**
     * A body rule keeps the real size (contract rule 2): the 2x body fell
     * DROP frame blocks = 2 * DROP world blocks. Gulliver charges that by
     * its rule for size 2, which the control body is asked directly; vanilla
     * would charge DROP - 3 in the frame and 2 * DROP - 3 in the world.
     */
    private void fallDamage() {
        Pair big = pair(1, FALL), small = pair(-3, FALL);
        if (big == null || small == null || control == null) {
            SelfTest.check(false, "R4 Gulliver: the fall pairs are missing");
            return;
        }
        float before = control.getHealth();
        //#if MC >= 1.21.2
        control.causeFallDamage(Math.scalb(DROP, 1), 1.0F, control.damageSources().fall());
        //#else
        //$$ // 1.21.1 and 1.20.1 count a fall up to the move that lands (D452): the distance of vanilla's own arc before it
        //$$ double v = 0.0D, fell = 0.0D;
        //$$ while (fell - (v = (v - 0.08D) * 0.98D) < DROP) fell -= v;
        //$$ control.causeFallDamage((float) (fell * 2.0D), 1.0F, control.damageSources().fall());
        //#endif
        controlLoss = before - control.getHealth();
        float bigLoss = big.health0 - big.b.getHealth(), smallLoss = small.health0 - small.b.getHealth();
        //#if MC >= 1.21.2
        float frameVanilla = (float) (DROP - 3.0D), worldVanilla = (float) (Math.scalb(DROP, 1) - 3.0D);
        //#else
        //$$ float frameVanilla = (float) Math.ceil(fell - 3.0D), worldVanilla = (float) Math.ceil(fell * 2.0D - 3.0D);
        //#endif
        SelfTest.check(bigLoss > 0.0F && bigLoss == controlLoss && bigLoss != frameVanilla && bigLoss != worldVanilla && smallLoss == 0.0F,
                "R4 Gulliver: fall damage is Gulliver's rule for the real size at the world distance: the 2x body falling " + DROP
                        + " frame blocks takes " + bigLoss + " (Gulliver unframed " + controlLoss + ", vanilla " + frameVanilla + " in the frame, "
                        + worldVanilla + " in the world), the 1/8 body " + smallLoss);
    }

    // ------------------------------------------------------------------ Gulliver, by reflection (no compile dependency)

    private static Method resize, residual;

    private static boolean gb$r4gResize(Entity e, float size) {
        try {
            if (resize == null) resize = Class.forName("gulliver.api.IResizeableLiving").getMethod("setBaseSize", float.class);
            resize.invoke(e, size);
            return true;
        } catch (ReflectiveOperationException | LinkageError x) {
            return false;
        }
    }

    /** gulliver.api.ScaleFrame.residualSize(e), NaN when it can't be asked. */
    private static float gb$r4gResidual(Entity e) {
        try {
            if (residual == null) residual = Class.forName("gulliver.api.ScaleFrame").getMethod("residualSize", Entity.class);
            return (Float) residual.invoke(null, e);
        } catch (ReflectiveOperationException | LinkageError x) {
            return Float.NaN;
        }
    }
}
