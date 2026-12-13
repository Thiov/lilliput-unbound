package gulliverblocks.client;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
//#if MC >= 1.21.2
import net.minecraft.client.renderer.state.level.LevelRenderState;
//#else
//$$
//#endif
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The player scenario of round 5 (docs/status/R5-client.md): a real local
 * player walks, jumps, swims and mines in scaled content, the way the owner
 * played in play-test 1, and the client checks what the golden pictures
 * never saw. Enabled only with {@code -Dlilliput_unbound.playtest=true}
 * (gradle {@code -Pplaytest}, {@code scripts/playtest.sh}) in a singleplayer
 * world named "playtest" (superflat void, created on first use).
 *
 * The player is driven through vanilla's own inputs (movement and jump
 * keys, the attack key with a grabbed mouse), so every client path a person
 * uses runs: input, prediction, movement packets, the server's movement
 * check, the lattice hands. Measured per station:
 * <ul>
 * <li>server position corrections the client receives (a "moved wrongly"
 *     rubber-band; must be zero),</li>
 * <li>the client's and the server's position after the station (must agree),</li>
 * <li>the station's own expectation (stepped up 1/2, stopped at the 2x wall,
 *     on top after the jump, rising in 8x water, the block broke after
 *     several ticks with a crack, the drop carries the block's scale).</li>
 * </ul>
 * One line "LILLIPUT UNBOUND PLAYER SCENARIO PASS|FAIL", then the game quits.
 */
public final class LatticePlayerScenario {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.playtest");
    static final String TAG = "LILLIPUT UNBOUND PLAYER SCENARIO";

    /** Server position corrections received on the client thread (MixinClientPacketListenerPlaytest). */
    public static int corrections;
    /** Server corrections of the vehicle the player steers (MixinClientPacketListenerPlaytest; R7 entities, D380). */
    public static int vehicleCorrections;
    /** While true the mouse counts as grabbed: vanilla continues an attack only then (MixinMouseHandlerPlaytest). */
    public static boolean holdingAttack;

    /** Ticks a station waits after its setup (chunks, lattice packets, the teleport) before driving. */
    private static final int SETTLE = 40;
    /** Ticks after the keys are let go before the station is judged. */
    private static final int AFTER = 15;
    /** Floor height: the player stands at y = FLOOR + 1. */
    private static final int FLOOR = 99;

    private static final List<String[]> CHECKS = new ArrayList<>();
    private static final List<Station> STATIONS = new ArrayList<>();
    private static int ticks, station = -1, stationTicks;
    /** Corrections in the baseline stations (the client without marker shapes, as in play-test 1). */
    private static int baselineCorrections;
    private static int baselines;
    private static boolean finished;

    private LatticePlayerScenario() {}

    // ------------------------------------------------------------------ the stations

    /** Per-tick record of a walking station. */
    private static final class Stats {
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        int waterTicks, swimTicks;
        double startY, endX, endY, endZ;
        double diff;
        int corrections;
    }

    private abstract static class Station {
        final String name;

        Station(String name) {
            this.name = name;
        }

        /** On the server thread, at the station's first tick. */
        abstract void setup(MinecraftServer server, ServerLevel world);

        /** Client tick t after the settle (0-based); true when done. */
        abstract boolean drive(Minecraft mc, LocalPlayer p, int t);

        /** After the keys were let go and the player settled. */
        abstract void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp);
    }

    /**
     * A walk along +x from (x0, FLOOR + 1, z0 + 0.5): forward held for
     * {@code walk} ticks, jump held in [jumpFrom, jumpTo).
     */
    private static final class Walk extends Station {
        final double x0, y0, z0;
        final int walk, jumpFrom, jumpTo;
        final Consumer<LatticeWorld> build;
        final Judge judge;
        final Stats s = new Stats();
        /** Run without the client's marker shapes (play-test 1 as it was): only counted, never judged. */
        boolean baseline;
        /** Forward held while walking (off: only jump, e.g. swimming straight up). */
        boolean forward = true;

        Walk still() {
            forward = false;
            return this;
        }

        interface Judge {
            /** Null when the station did what it should, else what went wrong. */
            @Nullable String check(Stats s);
        }

        Walk asBaseline() {
            Walk b = new Walk(name + " (baseline)", x0, y0, z0, walk, jumpFrom, jumpTo, build, judge);
            b.baseline = true;
            return b;
        }

        Walk(String name, double x0, double y0, double z0, int walk, int jumpFrom, int jumpTo, Consumer<LatticeWorld> build, Judge judge) {
            super(name);
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.walk = walk;
            this.jumpFrom = jumpFrom;
            this.jumpTo = jumpTo;
            this.build = build;
            this.judge = judge;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            build.accept(LatticeWorld.of(world));
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %.4f %.4f -90 0", x0, y0, z0));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            if (t == 0) s.startY = p.getY();
            boolean go = t < walk;
            mc.options.keyUp.setDown(go && forward);
            mc.options.keyJump.setDown(go && t >= jumpFrom && t < jumpTo);
            p.setYRot(-90.0F);
            p.setXRot(0.0F);
            s.minY = Math.min(s.minY, p.getY());
            s.maxY = Math.max(s.maxY, p.getY());
            s.maxX = Math.max(s.maxX, p.getX());
            if (p.isInWater()) s.waterTicks++;
            if (p.isSwimming()) s.swimTicks++;
            return !go;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            s.endX = p.getX();
            s.endY = p.getY();
            s.endZ = p.getZ();
            s.diff = sp == null ? Double.NaN : lag(sp.position());
            s.corrections = corrections;
            if (baseline) {
                baselineCorrections += s.corrections;
                GulliverBlocks.LOGGER.info("playtest baseline (no client marker shapes) {}: {} corrections, client-server {}, end y {}",
                        name, s.corrections, s.diff, s.endY);
                return;
            }
            String own = judge.check(s);
            boolean ok = own == null && s.corrections == 0 && s.diff < 1.0E-4D;
            String detail = String.format(java.util.Locale.ROOT,
                    "%d corrections, client-server %.6f, end (%.4f, %.4f, %.4f), y %.4f..%.4f, max x %.4f, in water %d, swimming %d",
                    s.corrections, s.diff, s.endX, s.endY, s.endZ, s.minY, s.maxY, s.maxX, s.waterTicks, s.swimTicks);
            check(ok, name + ": " + (own == null ? "" : own + "; ") + detail);
        }
    }

    /**
     * Mining one lattice block in survival, the way a person does: look at it,
     * press and hold the attack key. Checks the crosshair hit (lattice and
     * cell), the outline's size, that breaking takes several ticks with the
     * crack drawn on the client, and the drop's item and scale.
     */
    private static class Mine extends Station {
        final Cell target;
        final BlockState state;
        final @Nullable Item tool;
        final Item drop;
        final double standX, standZ;
        int stage = -1, brokeAt = -1, crackTicks;
        /** Lattice hit effects and break bursts before the attack (D272). */
        int hits0, bursts0;
        /** Mined in creative: breaks at once, no drop, a break burst (D281). */
        boolean creative;
        /** A block beside the target in the same world cell that must stay (no sweep, D245). */
        @Nullable Cell stays;
        /** A world block taken whole on vanilla's path, dropping at the body's lattice (D247); {@link #instant}: at once, no crack. */
        boolean instantWorld, instant;
        int dropLattice = Integer.MIN_VALUE;
        double outlineWidth = Double.NaN;
        String aim = "no aim check";
        boolean aimOk;
        double outline = Double.NaN;
        /** Moving while mining (play-test 4): 1 = strafing left and right, aim kept on the block's centre; 2 = a fixed aim and small steps. */
        int strafe;
        /** Ticks per leg of the strafing. */
        int leg = 8;
        int starts0, starts = -1, offTarget;
        String firstOff = "";
        /** The drop as the client sees it (play-test 4): ticks after the break, offset from the block's centre, velocity, rise. */
        int dropSeen = -1;
        @Nullable Vec3 dropOff, dropVel;
        double dropY0, dropPeak, dropLastVy;
        /** The drop vanished (picked up) while still rising: its rise can't be judged. */
        boolean dropCutShort;
        final StringBuilder dropTrace = new StringBuilder();

        Mine strafing(int mode) {
            strafe = mode;
            return this;
        }

        Mine legs(int ticks) {
            leg = ticks;
            return this;
        }

        Mine(String name, Cell target, BlockState state, @Nullable Item tool, Item drop, double standX, double standZ) {
            super(name);
            this.target = target;
            this.state = state;
            this.tool = tool;
            this.drop = drop;
            this.standX = standX;
            this.standZ = standZ;
        }

        double size() {
            return Math.scalb(1.0D, target.k());
        }

        Vec3 centre() {
            double s = size();
            return new Vec3((target.x() + 0.5D) * s, (target.y() + 0.5D) * s, (target.z() + 0.5D) * s);
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            LatticeWorld w = LatticeWorld.of(world);
            String err = w.place(target.k(), target.x(), target.y(), target.z(), state, true);
            if (stays != null) w.place(stays.k(), stays.x(), stays.y(), stays.z(), state, true);
            if (err != null) GulliverBlocks.LOGGER.info("playtest {}: place failed: {}", name, err);
            command(server, creative ? "gamemode creative @p" : "gamemode survival @p");
            command(server, "clear @p");
            if (tool != null) command(server, "item replace entity @p weapon.mainhand with " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(tool));
            command(server, "kill @e[type=item]");
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f", standX, FLOOR + 1, standZ));
        }

        int wantDrop() {
            return dropLattice == Integer.MIN_VALUE ? target.k() : dropLattice;
        }

        /** A world block a body takes whole on vanilla's path (instant), dropping at lattice {@code k}, outlined {@code width} wide. */
        Mine instantWorld(int k, double width) {
            instant = true;
            return world(k, width);
        }

        /** A world block a body takes whole on vanilla's path (with vanilla's crack), dropping at lattice {@code k}. */
        Mine world(int k, double width) {
            instantWorld = true;
            dropLattice = k;
            outlineWidth = width;
            return this;
        }

        Mine creative() {
            creative = true;
            return this;
        }

        Mine beside(Cell other) {
            stays = other;
            return this;
        }

        private void look(LocalPlayer p) {
            Vec3 eye = p.getEyePosition();
            Vec3 d = centre().subtract(eye);
            float yaw = (float) (Math.atan2(-d.x, d.z) * 180.0D / Math.PI);
            float pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0D / Math.PI);
            p.setYRot(yaw);
            p.setXRot(pitch);
            p.yRotO = yaw;
            p.xRotO = pitch;
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            if (strafe != 2 || t <= 3) look(p);
            if (strafe != 0 && t > 3 && brokeAt < 0) {
                boolean left = strafe == 1 ? ((t + leg / 2) / leg) % 2 == 0 : ((t + 1) / 2) % 2 == 0;
                mc.options.keyLeft.setDown(left);
                mc.options.keyRight.setDown(!left);
                // towards the block too: strafing around a point alone spirals away from it, out of reach
                if (strafe == 1) mc.options.keyUp.setDown(true);
                LatticeTargeting.Where there = LatticeTargeting.where(target);
                if (there != null && !there.state().isAir() && !(mc.hitResult instanceof LatticeBlockHitResult h && h.cell().equals(target))) {
                    if (offTarget++ == 0) firstOff = String.format(java.util.Locale.ROOT, "tick %d, eye %.3f from the block's centre, reach %.3f, %s", t - 3,
                            p.getEyePosition().distanceTo(centre()), p.blockInteractionRange(), describe(mc));
                }
            } else if (strafe != 0) {
                mc.options.keyLeft.setDown(false);
                mc.options.keyRight.setDown(false);
                mc.options.keyUp.setDown(false);
            }
            if (t == 2) {
                // the crosshair (9.1) and the outline (14.5) before mining
                if (instantWorld && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b && !(b instanceof LatticeBlockHitResult)) {
                    aimOk = b.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && b.getBlockPos().equals(new net.minecraft.core.BlockPos(target.x(), target.y(), target.z()));
                    aim = "hit world block " + b.getBlockPos() + " " + mc.level.getBlockState(b.getBlockPos());
                } else if (mc.hitResult instanceof LatticeBlockHitResult h) {
                    aimOk = h.cell().equals(target);
                    aim = "hit lattice " + h.lattice() + " cell " + h.cell() + (aimOk ? "" : " (expected " + target + ")");
                } else {
                    aim = "hit " + (mc.hitResult == null ? "none" : mc.hitResult.getType() + " " + mc.hitResult.getClass().getSimpleName()
                            + (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b ? " at " + b.getBlockPos()
                            + " " + mc.level.getBlockState(b.getBlockPos()) : ""));
                }
                //#if MC >= 1.21.2
                LevelRenderState rs = new LevelRenderState();
                if (LatticeTargeting.extractOutline(mc.gameRenderer.mainCamera(), rs) && rs.blockOutlineRenderState != null) {
                    VoxelShape sh = rs.blockOutlineRenderState.shape();
                //#else
                //$$ Outlines.Placed placed = LatticeTargeting.outline();
                //$$ if (placed != null) {
                //$$     VoxelShape sh = placed.shape();
                //#endif
                    outline = sh.max(Direction.Axis.X) - sh.min(Direction.Axis.X);
                } else if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult b) {
                    // vanilla's own outline: the world block's shape
                    VoxelShape sh = mc.level.getBlockState(b.getBlockPos()).getShape(mc.level, b.getBlockPos());
                    outline = sh.isEmpty() ? 0.0D : sh.max(Direction.Axis.X) - sh.min(Direction.Axis.X);
                }
            }
            if (t == 3) {
                hits0 = ClientLatticeLevel.hitEffectsShown;
                bursts0 = ClientLatticeLevel.destroyEffectsShown;
                starts0 = LatticeHandsClient.startsSent;
                KeyMapping.click(mc.options.keyAttack.getDefaultKey()); // the scripts write default key bindings
                mc.options.keyAttack.setDown(true);
                holdingAttack = true;
            }
            if (t > 3) {
                LatticeTargeting.Where w = LatticeTargeting.where(target);
                int now = -1;
                if (w != null && w.level() instanceof ClientLatticeLevel l) now = l.breakingAt(w.pos().asLong());
                else if (instantWorld && mc.gameMode != null) now = mc.gameMode.getDestroyStage(); // vanilla's own crack on a world block
                if (now >= 0) crackTicks++;
                stage = Math.max(stage, now);
                boolean gone = w == null || w.state().isAir();
                if (brokeAt < 0 && gone) {
                    brokeAt = t - 3;
                    starts = LatticeHandsClient.startsSent - starts0;
                }
                if (brokeAt >= 0 && !creative) {
                    Vec3 c = centre();
                    double r = Math.max(1.5D, size() * 2.0D);
                    boolean found = false;
                    for (ItemEntity e : mc.level.getEntitiesOfClass(ItemEntity.class, new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r))) {
                        if (!e.getItem().is(drop)) continue;
                        if (dropSeen < 0) {
                            dropSeen = t - 3 - brokeAt;
                            dropOff = e.position().subtract(c);
                            dropVel = e.getDeltaMovement();
                            dropY0 = dropPeak = e.getY();
                        }
                        dropPeak = Math.max(dropPeak, e.getY());
                        dropLastVy = e.getDeltaMovement().y;
                        found = true;
                        if (dropTrace.length() < 400) dropTrace.append(String.format(java.util.Locale.ROOT, " %d:%.3f/%.3f%s", e.tickCount,
                                (e.getY() - c.y) / Math.scalb(1.0D, wantDrop()), e.getDeltaMovement().y / Math.scalb(1.0D, wantDrop()), e.onGround() ? "g" : ""));
                        break;
                    }
                    if (!found && dropSeen >= 0 && dropLastVy > 0.0D) dropCutShort = true;
                }
            }
            boolean done = t > 300 || (brokeAt >= 0 && t > brokeAt + 3 + 12);
            if (done) {
                mc.options.keyAttack.setDown(false);
                holdingAttack = false;
            }
            return done;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            Vec3 c = centre();
            double r = Math.max(1.5D, size() * 2.0D);
            List<ItemEntity> drops = mc.level.getEntitiesOfClass(ItemEntity.class, new AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r));
            String dropText = "no drop";
            boolean dropOk = false;
            for (ItemEntity e : drops) {
                int k = ItemScale.of(e.getItem());
                dropText = e.getItem().getItem() + " x" + e.getItem().getCount() + " scale " + k;
                if (e.getItem().is(drop) && k == wantDrop()) {
                    dropOk = true;
                    break;
                }
            }
            if (!dropOk) {
                // picked up already (the player stands close)
                for (net.minecraft.world.item.ItemStack st : p.getInventory().getNonEquipmentItems()) {
                    if (st.is(drop) && ItemScale.of(st) == wantDrop()) {
                        dropOk = true;
                        dropText = "picked up " + st.getItem() + " x" + st.getCount() + " scale " + wantDrop();
                        break;
                    }
                }
            }
            boolean outlineOk = Double.isNaN(outlineWidth) ? Math.abs(outline - size()) < 1.0E-6D : Math.abs(outline - outlineWidth) < 1.0E-3D;
            boolean stayed = true;
            if (stays != null) {
                LatticeTargeting.Where sw = LatticeTargeting.where(stays);
                stayed = sw != null && sw.state().is(state.getBlock());
                dropText += stayed ? "; the other 1/8 block stayed" : "; the other 1/8 block is gone (swept)";
            }
            boolean timeOk = instant ? brokeAt >= 0 && brokeAt <= 2 : creative ? brokeAt >= 0 && brokeAt <= 4 : brokeAt > 1 && stage >= 1;
            if (creative) dropOk = true; // creative breaking drops nothing
            // a lattice block sounds and shows like vanilla while mined and when it breaks (D272); world blocks are vanilla's own
            int hits = ClientLatticeLevel.hitEffectsShown - hits0, bursts = ClientLatticeLevel.destroyEffectsShown - bursts0;
            boolean effectsOk = target.k() == 0 || ((creative || hits >= 1) && bursts >= 1);
            dropText += "; " + hits + " hit effects, " + bursts + " break bursts";
            // the drop in units of its own scale (vanilla: seen with the break, within 0.25 of the centre, popping up at 0.2 per tick)
            double u = Math.scalb(1.0D, wantDrop());
            if (dropSeen >= 0 && dropOff != null && dropVel != null) dropText += String.format(java.util.Locale.ROOT,
                    "; drop seen %d ticks after the break at (%.2f, %.2f, %.2f) from the centre, velocity (%.3f, %.3f, %.3f), rose %.3f (all in the drop's blocks)",
                    dropSeen, dropOff.x / u, dropOff.y / u, dropOff.z / u, dropVel.x / u, dropVel.y / u, dropVel.z / u, (dropPeak - dropY0) / u);
            // a drop shows with the break and hops like vanilla's (D292, D293): vanilla is 1 tick and 0.224 blocks
            // drop feel is judged at the standing stations; a strafing station judges mining continuity (its drop flickers)
            boolean dropFeelOk = creative || strafe != 0 || dropSeen < 0 || (dropSeen <= 3 && (dropCutShort || (dropPeak - dropY0) / u > 0.15D));
            if (dropTrace.length() > 0) GulliverBlocks.LOGGER.info("playtest {}: drop age:height/speed{}", name, dropTrace);
            boolean strafeOk = strafe == 0 || (starts == 1 && offTarget == 0);
            if (strafe != 0) dropText += "; moving: " + starts + " mining starts, off the block " + offTarget + " ticks" + (offTarget > 0 ? " (first: " + firstOff + ")" : "");
            boolean ok = aimOk && outlineOk && timeOk && dropOk && dropFeelOk && stayed && effectsOk && strafeOk && corrections == 0;
            check(ok, String.format(java.util.Locale.ROOT, "%s: %s; outline %.4f wide (block %.4f); broke after %d ticks, crack up to stage %d"
                            + " (%d ticks shown); %s; %d corrections",
                    name, aim, outline, size(), brokeAt, stage, crackTicks, dropText, corrections));
        }
    }

    private static void stations(boolean gulliver) {
        STATIONS.clear();
        // Size 1. Lane i runs along +x at z = 8i, x 0..24 on a stone floor at y = FLOOR.
        STATIONS.add(new Walk("step onto a 1/2 slab", 0.5D, FLOOR + 1, 0.5D, 45, -1, -1, w -> {
            floor(w, 0);
            // the lower half of world cells x = 4, z = -1..1: 1/2 stone (lattice -1), the upper half air
            fill(w, -1, 8, 2 * (FLOOR + 1), -2, 9, 2 * (FLOOR + 1), 3, Blocks.STONE.defaultBlockState());
        }, s -> Math.abs(s.maxY - (FLOOR + 1.5D)) < 1.0E-6D && s.endX > 6.0D ? null
                : "expected to step up to y " + (FLOOR + 1.5D) + " and walk on past x 6"));
        STATIONS.add(new Walk("jump onto a block of 1/2 blocks", 0.5D, FLOOR + 1, 8.5D, 40, 25, 29, w -> {
            floor(w, 8);
            // world cells x = 4..8, z = 7..9 filled with 1/2 stone, one 1/2 cobblestone in each (mixed: the cells stay split)
            fill(w, -1, 8, 2 * (FLOOR + 1), 14, 17, 2 * (FLOOR + 1) + 1, 19, Blocks.STONE.defaultBlockState());
            for (int x = 9; x <= 17; x += 2)
                for (int z = 14; z <= 19; z += 2) w.place(-1, x, 2 * (FLOOR + 1) + 1, z, Blocks.COBBLESTONE.defaultBlockState(), true);
        }, s -> Math.abs(s.endY - (FLOOR + 2.0D)) < 1.0E-6D && s.endX > 4.0D ? null : "expected to jump up and end on top (y " + (FLOOR + 2.0D) + ")"));
        STATIONS.add(new Walk("walk into a 2x wall", 0.5D, FLOOR + 1, 16.5D, 40, -1, -1, w -> {
            floor(w, 16);
            // a 2x stone (lattice 1) covering world x 4..5, y FLOOR+1..FLOOR+2, z 16..17
            w.place(1, 2, (FLOOR + 1) / 2, 8, Blocks.STONE.defaultBlockState(), true);
        }, s -> Math.abs(s.endX - 3.7D) < 1.0E-3D && Math.abs(s.endY - (FLOOR + 1)) < 1.0E-6D ? null
                : "expected to stop at x 3.7 in front of the wall"));
        STATIONS.add(new Walk("walk over 1/8 pebbles", 0.5D, FLOOR + 1, 24.5D, 45, -1, -1, w -> {
            floor(w, 24);
            // a row of 1/8 stone pebbles (lattice -3) across the lane at world x 4.25
            for (int z = 24 * 8 - 8; z < 24 * 8 + 16; z += 3) w.place(-3, 34, 8 * (FLOOR + 1), z, Blocks.STONE.defaultBlockState(), true);
        }, s -> Math.abs(s.maxY - (FLOOR + 1.125D)) < 1.0E-6D && s.endX > 6.0D ? null
                : "expected to step over the 1/8 pebbles (y " + (FLOOR + 1.125D) + ") and walk on"));
        STATIONS.add(new Walk("swim up in 8x water", 68.0D, 104.5D, 68.0D, 60, 0, 60, w -> {
            // an 8x basin: 8x stone floor and walls (lattice 3) around one 8x water source at world 64..71, 104..111
            for (int x = 7; x <= 9; x++)
                for (int z = 7; z <= 9; z++) {
                    w.place(3, x, 12, z, Blocks.STONE.defaultBlockState(), true);
                    if (x != 8 || z != 8) w.place(3, x, 13, z, Blocks.STONE.defaultBlockState(), true);
                }
            w.place(3, 8, 13, 8, Blocks.WATER.defaultBlockState(), true);
        }, s -> s.waterTicks > 50 && s.maxY > s.startY + 3.0D ? null : "expected to be in water and rise holding jump").still());
        // The first three again without the client's marker shapes, first: the scenario must see play-test 1's bug.
        List<Station> base = new ArrayList<>();
        for (int i = 0; i < 3; i++) base.add(((Walk) STATIONS.get(i)).asBaseline());
        baselines = base.size();
        STATIONS.addAll(0, base);
        // Mining in survival, by hand and with a pickaxe.
        STATIONS.add(new Mine("mine a 1/2 dirt by hand", new Cell(-1, 2 * 6, 2 * (FLOOR + 1), 2 * 32), Blocks.DIRT.defaultBlockState(), null,
                Items.DIRT, 4.5D, 32.25D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 32);
                super.setup(server, world);
            }
        });
        STATIONS.add(new Mine("mine a 2x stone with a pickaxe", new Cell(1, 4, (FLOOR + 1) / 2, 20), Blocks.STONE.defaultBlockState(),
                Items.DIAMOND_PICKAXE, Items.COBBLESTONE, 6.0D, 41.0D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 40);
                super.setup(server, world);
            }
        });
        // A normal player mines one 1/8 log of a world cell; the other stays (D245: no sweep within the handling window).
        STATIONS.add(new Mine("mine one 1/8 log by hand", new Cell(-3, 8 * 6 + 1, 8 * (FLOOR + 1), 8 * 48 + 2), Blocks.OAK_LOG.defaultBlockState(),
                null, Items.OAK_LOG, 4.5D, 48.3D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 48);
                super.setup(server, world);
            }
        }.beside(new Cell(-3, 8 * 6 + 5, 8 * (FLOOR + 1), 8 * 48 + 5)));
        // A 1/2 chest: its lid stays open while the menu is open and closes after (play-test 3, D280).
        STATIONS.add(new ChestLid("a 1/2 chest's lid follows its menu", new Cell(-1, 2 * 6, 2 * (FLOOR + 1), 2 * 112), 4.5D, 112.25D));
        // Play-test 4 (R5 hands timing, D290-D299).
        STATIONS.add(new Place("place a 1/2 dirt on a normal block in a fresh area", new Vec3(6.25D, FLOOR + 1.0D, 128.25D),
                new Cell(-1, 12, 2 * (FLOOR + 1), 256), 4.5D, 128.25D));
        // Items whose use aims by itself (1.0.0 play-test: a scaled bucket crashed the 1.21.1 client at the click).
        STATIONS.add(new Pour("pour a 1/2 water bucket by the use key", "water_bucket", new Vec3(6.25D, FLOOR + 1.0D, 704.25D),
                new Cell(-1, 12, 2 * (FLOOR + 1), 1408), 4.5D, 704.25D, Blocks.WATER));
        STATIONS.add(new Pour("put a 1/2 lily pad on 1/2 water by the use key", "lily_pad", new Vec3(6.25D, FLOOR + 1.4D, 704.25D),
                new Cell(-1, 12, 2 * (FLOOR + 1) + 1, 1408), 4.5D, 704.25D, Blocks.LILY_PAD));
        STATIONS.add(new UseClose("open a 1/2 chest from up close", new Cell(-1, 12, 2 * (FLOOR + 1), 2 * 136), 136, null));
        STATIONS.add(new UseClose("open a 1/2 chest from up close holding a 1/2 dirt", new Cell(-1, 12, 2 * (FLOOR + 1), 2 * 138), 138,
                "minecraft:dirt[lilliput_unbound:scale=-1] 8"));
        for (int mode = 1; mode <= 2; mode++) {
            int lane = 136 + 8 * mode;
            STATIONS.add(new Mine(mode == 1 ? "mine a 1/2 log while strafing" : "mine a 1/2 log while stepping about with a fixed aim",
                    new Cell(-1, 2 * 6, 2 * (FLOOR + 1), 2 * lane), Blocks.OAK_LOG.defaultBlockState(), null, Items.OAK_LOG, 4.5D, lane + 0.25D) {
                @Override
                void setup(MinecraftServer server, ServerLevel world) {
                    floor(LatticeWorld.of(world), lane);
                    super.setup(server, world);
                }
            }.strafing(mode));
        }
        STATIONS.add(new Mine("mine a normal dirt by hand (vanilla, the reference for drops)", new Cell(0, 6, FLOOR + 1, 160), Blocks.DIRT.defaultBlockState(),
                null, Items.DIRT, 4.5D, 160.5D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 160);
                super.setup(server, world);
            }
        }.world(0, 1.0D));
        // Round 12 boats (play-test 8, D438-D441): a body rides only a vehicle of its own size or bigger; a scaled boat
        // touches bodies in its own units (its push zone is its box plus 0.2 of its blocks, not 0.2 world blocks).
        STATIONS.add(new Board("size 1: click a 1/8 boat, stay out", 264, false, -3, false));
        STATIONS.add(new Board("size 1: click a normal boat, board it", 268, false, 0, true));
        STATIONS.add(new Board("size 1: click a 2x boat, board it", 272, false, 1, true));
        STATIONS.add(new Board("size 1: click a 1/8 minecart, stay out", 276, true, -3, false));
        STATIONS.add(new Board("size 1: click a normal minecart, board it", 280, true, 0, true));
        STATIONS.add(new Near("size 1: stand 0.1 from a 1/8 boat on land, not pushed off", 284, -3, false, false));
        STATIONS.add(new Near("size 1: walk into a 1/8 boat on land, up to its drawn box", 288, -3, false, true));
        STATIONS.add(new Near("size 1: walk into a 1/8 boat on water, up to its drawn box", 292, -3, true, true));
        STATIONS.add(new OnTop("size 1: get onto a normal boat and stand on it (vanilla, the reference)", 300, 0, true));
        STATIONS.add(new OnTop("size 1: jump onto a 2x boat and stand on it", 296, 1, true));
        STATIONS.add(new OnTop("size 1: stand on a normal boat on water (vanilla, the reference)", 340, 0, false, 1));
        STATIONS.add(new OnTop("size 1: stand on a 2x boat on water", 336, 1, false, 1));
        contactStations(600);
        if (!gulliver) {
            only();
            return;
        }
        // At 1/8 (Gulliver): a tiny's first hour, D241. Lanes z = 56.. along +x; one body block is 1/8.
        // Gulliver's pickup (play-test 5): a normal player picks up a 1/4 chicken, on the floor and on 1/2 blocks.
        STATIONS.add(new PickUp("pick up a 1/4 chicken", 184, false));
        STATIONS.add(new PickUp("pick up a 1/4 chicken standing on 1/2 blocks", 192, true));
        // play-test 7: a normal player's 1/8 bow shoots a 1/8 arrow, drawn at 1/8, on the server's path (D405)
        STATIONS.add(new Shot("size 1: shoot a normal bow (vanilla, the reference)", 224, 0, "bow"));
        STATIONS.add(new Shot("size 1: shoot a 1/8 bow", 228, -3, "bow"));
        // play-test 7: a 1/8 arrow and then a normal one stuck in the player keep their sizes (D406)
        STATIONS.add(new Stuck("size 1: a 1/8 arrow, then a normal one, stick at their sizes", 220, new int[]{-3, 0}, new float[]{0.125F, 1.0F}));
        // Round 13: a living mount too small for you (D438) is refused on the client too: no seat, no arm swing (D468).
        STATIONS.add(new Mount("size 1: click a normal saddled pig, ride it (vanilla, the reference)", 360, "pig", 1.0D, 0.45D, true));
        STATIONS.add(new Mount("size 1: click a 1/8 saddled pig, the arm stays still", 364, "pig", 0.125D, 0.06D, false));
        STATIONS.add(new Mount("size 1: click a 1/8 saddled strider, the arm stays still", 368, "strider", 0.125D, 0.06D, false));
        STATIONS.add(new Mount("size 1: click a 1/8 horse, the arm stays still", 372, "horse", 0.125D, 0.09D, false));
        STATIONS.add(new Mount("size 1: click a 1/8 camel, the arm stays still", 376, "camel", 0.125D, 0.11D, false));
        //#if MC >= 1.21.10
        STATIONS.add(new Mount("size 1: click a 1/8 harnessed happy ghast, the arm stays still", 380, "happy_ghast", 0.125D, 0.25D, false));
        //#endif
        //#if MC >= 1.21.11
        STATIONS.add(new Mount("size 1: click a 1/8 tame nautilus, the arm stays still", 384, "nautilus", 0.125D, 0.06D, false));
        //#endif
        // Round 12 boats at 2x (Gulliver): a giant doesn't fit a normal boat, a 2x boat it does (D438).
        STATIONS.add(new Mount("size 1: steer a 2x horse up a step of 2x blocks", 396, "horse", 2.0D, 1.4D, true).steered());
        STATIONS.add(new Command("become 2x", "basesize 2 @p", 100));
        STATIONS.add(new Board("2x: click a normal boat, stay out", 304, false, 0, false));
        STATIONS.add(new Board("2x: click a 2x boat, board it", 308, false, 1, true));
        STATIONS.add(new Command("become 4x", "basesize 4 @p", 120));
        STATIONS.add(new Board("4x: click a 4x boat, board it", 430, false, 2, true));
        STATIONS.add(new Board("4x: click an 8x boat, board it", 470, false, 3, true));
        STATIONS.add(new Command("become 8x", "basesize 8 @p", 140));
        STATIONS.add(new Board("8x: click an 8x boat, board it", 510, false, 3, true));
        STATIONS.add(new Board("8x: click an 8x boat from 1.8 of its blocks away, board it", 530, false, 3, true).from(1.8D).onAir());
        STATIONS.add(new Board("8x: click a 4x boat, stay out", 550, false, 2, false));
        // An 8x pool one 8x block deep: the giant pushes against its shore, jumps and stands on the 8x bank (D543).
        STATIONS.add(new Walk("8x: climb out of an 8x pool", 68.0D, 104.5D, 572.0D, 160, 0, 160, w -> {
            for (int x = 7; x <= 24; x++) // a bank long enough for the walk: the next stations need a living player
                for (int z = 70; z <= 72; z++) {
                    w.place(3, x, 12, z, Blocks.STONE.defaultBlockState(), true);
                    if (x != 8 || z != 71) w.place(3, x, 13, z, Blocks.STONE.defaultBlockState(), true);
                }
            w.place(3, 8, 13, 71, Blocks.WATER.defaultBlockState(), true);
        }, s -> s.maxY >= 112.0D && s.maxX > 73.0D ? null : "expected to climb out of the 8x pool onto its bank (y 112, x beyond 73)"));
        STATIONS.add(new Command("become 1/8", "basesize 0.125 @p", 120));
        STATIONS.add(new Walk("1/8: walk into a wall of 1/4 blocks", 3.5D, FLOOR + 1, 56.5D, 40, -1, -1, w -> {
            floor(w, 56);
            fill(w, -2, 16, 4 * (FLOOR + 1), 4 * 56 - 4, 16, 4 * (FLOOR + 1) + 1, 4 * 56 + 7, Blocks.STONE.defaultBlockState());
        }, s -> Math.abs(s.endX - (4.0D - 0.0375D)) < 1.0E-3D ? null : "expected to stop at x " + (4.0D - 0.0375D)));
        STATIONS.add(new Walk("1/8: jump onto a 1/8 block", 3.5D, FLOOR + 1, 64.5D, 50, 30, 34, w -> {
            floor(w, 64);
            fill(w, -3, 32, 8 * (FLOOR + 1), 8 * 64 - 8, 71, 8 * (FLOOR + 1), 8 * 64 + 15, Blocks.STONE.defaultBlockState());
        }, s -> Math.abs(s.endY - (FLOOR + 1.125D)) < 1.0E-6D && s.endX > 4.0D ? null
                : "expected to jump onto the 1/8 block (y " + (FLOOR + 1.125D) + ")"));
        STATIONS.add(new Walk("1/8: swim up in a 1/8 pond", 4.5D, FLOOR + 1.13D, 72.5D, 60, 0, 60, w -> {
            floor(w, 72);
            // a 1/8 stone basin (lattice -3) on the floor: 8 x 4 x 8 cells, water 6 x 3 x 6 inside
            int x0 = 32, z0 = 8 * 72, y0 = 8 * (FLOOR + 1);
            fill(w, -3, x0, y0, z0, x0 + 7, y0, z0 + 7, Blocks.STONE.defaultBlockState());
            for (int x = x0; x <= x0 + 7; x++)
                for (int z = z0; z <= z0 + 7; z++)
                    for (int y = y0 + 1; y <= y0 + 3; y++) {
                        boolean wall = x == x0 || z == z0 || x == x0 + 7 || z == z0 + 7;
                        w.place(-3, x, y, z, wall ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState(), true);
                    }
        }, s -> s.waterTicks > 40 && s.maxY >= FLOOR + 1.45D ? null
                // framed or not, the tiny reads the pond's own 1/8 water (framePlayers; else the fluid frame, D274) and rises to its surface
                : "expected to swim in the 1/8 pond and rise to its surface (y " + (FLOOR + 1.45D) + ") holding jump").still());
        STATIONS.add(new Walk("1/8: swim up in normal water", 5.5D, FLOOR + 1.1D, 80.5D, 60, 0, 60, w -> {
            floor(w, 80);
            // normal water two blocks deep in a stone basin: an ocean to a tiny
            for (int x = 3; x <= 7; x++)
                for (int z = 78; z <= 82; z++)
                    for (int y = FLOOR + 1; y <= FLOOR + 2; y++) {
                        boolean wall = x == 3 || z == 78 || x == 7 || z == 82;
                        w.place(0, x, y, z, wall ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState(), true);
                    }
        }, s -> s.waterTicks > 40 && s.maxY > s.startY + 0.5D ? null : "expected to swim in the water and rise holding jump").still());
        // Steering a 1/8 boat (R7 entities, D380): the client moves it in its frame as the server checks it. The
        // baseline steers unpredicted (as before D380) and is only logged: it shows what the server corrected then.
        STATIONS.add(new Boat("1/8: steer a 1/8 boat on normal water (baseline, unpredicted)", 248, false).asBaseline());
        STATIONS.add(new Boat("1/8: steer a 1/8 boat on 1/8 water", 240, true));
        STATIONS.add(new Boat("1/8: steer a 1/8 boat on normal water", 248, false));
        STATIONS.add(new Mount("1/8: steer a 1/8 horse up a step of 1/8 blocks", 388, "horse", 0.125D, 0.09D, true).steered());
        // Round 12 boats at 1/8 (D438-D441): a tiny boards a normal and a 1/8 boat, gets as close to a 1/8 boat as it is
        // drawn, steps or jumps onto it and stands on it and on a normal boat without the server correcting it.
        STATIONS.add(new Board("1/8: click a normal boat, board it", 312, false, 0, true));
        STATIONS.add(new Board("1/8: click a 1/8 boat, board it", 316, false, -3, true));
        STATIONS.add(new Near("1/8: stand 0.1 from a 1/8 boat on land, not pushed off", 320, -3, false, false));
        STATIONS.add(new Near("1/8: walk into a 1/8 boat on land, up to its drawn box", 324, -3, false, true));
        STATIONS.add(new OnTop("1/8: get onto a 1/8 boat and stand on it", 328, -3, true));
        STATIONS.add(new OnTop("1/8: stand on a normal boat", 332, 0, false));
        STATIONS.add(new Near("1/8: stand 0.1 from a normal boat on land, not pushed off", 344, 0, false, false));
        STATIONS.add(new Near("1/8: walk into a normal boat on land, up to its drawn box", 348, 0, false, true));
        STATIONS.add(new OnTop("1/8: stand on a 1/8 boat on 1/8 water", 352, -3, false, 2));
        STATIONS.add(new OnTop("1/8: stand on a normal boat on water", 356, 0, false, 1));
        STATIONS.add(new OnTop("1/8: stand on a normal boat that rises by a tracking step a tick", 392, 0, false, 1).rising());
        // Up close (play-test 3: a tiny right beside a tiny block couldn't break it, only from further away), D281.
        STATIONS.add(new Mine("1/8: mine a 1/8 dirt up close", new Cell(-3, 48, 8 * (FLOOR + 1), 8 * 104 + 4), Blocks.DIRT.defaultBlockState(),
                null, Items.DIRT, 6.3D, 104.56D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 104);
                super.setup(server, world);
            }
        });
        STATIONS.add(new Mine("1/8: break a 1/8 dirt up close in creative", new Cell(-3, 48, 8 * (FLOOR + 1), 8 * 106 + 4), Blocks.DIRT.defaultBlockState(),
                null, Items.DIRT, 6.3D, 106.56D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 106);
                super.setup(server, world);
            }
        }.creative());
        // Placing a 1/8 block on a normal block where no 1/8 content is yet (play-test 3, D282).
        STATIONS.add(new Place("1/8: place a 1/8 dirt on a normal block in a fresh area", new Vec3(6.06D, FLOOR + 1.0D, 120.56D),
                new Cell(-3, 48, 8 * (FLOOR + 1), 964), 5.6D, 120.56D));
        STATIONS.add(new Mine("1/8: pick a normal poppy, get a normal poppy", new Cell(0, 6, FLOOR + 1, 96), Blocks.POPPY.defaultBlockState(),
                null, Items.POPPY, 6.15D, 96.5D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 96);
                LatticeWorld.of(world).place(0, 6, FLOOR, 96, Blocks.GRASS_BLOCK.defaultBlockState(), true);
                super.setup(server, world);
            }
        }.instantWorld(0, 0.375D));
        // No carving (D271): a tiny breaks a normal dirt whole, at the ratio law's eighth of vanilla's speed, and gets a normal dirt, as with Gulliver alone (D301).
        STATIONS.add(new Mine("1/8: break a normal dirt by hand, get a normal dirt", new Cell(0, 6, FLOOR + 1, 88), Blocks.DIRT.defaultBlockState(),
                null, Items.DIRT, 5.75D, 88.5D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 88);
                super.setup(server, world);
            }
        }.world(0, 1.0D));
        // Play-test 4 at 1/8.
        STATIONS.add(new UseClose("1/8: open a 1/8 chest from up close", new Cell(-3, 8 * 6 + 4, 8 * (FLOOR + 1), 8 * 168 + 4), 168, null));
        STATIONS.add(new UseClose("1/8: open a 1/8 chest from up close holding a 1/8 dirt", new Cell(-3, 8 * 6 + 4, 8 * (FLOOR + 1), 8 * 170 + 4), 170,
                "minecraft:dirt[lilliput_unbound:scale=-3] 8"));
        STATIONS.add(new Mine("1/8: mine a 1/8 log while strafing", new Cell(-3, 8 * 6 + 4, 8 * (FLOOR + 1), 8 * 176 + 4), Blocks.OAK_LOG.defaultBlockState(),
                null, Items.OAK_LOG, 6.25D, 176.5625D) {
            @Override
            void setup(MinecraftServer server, ServerLevel world) {
                floor(LatticeWorld.of(world), 176);
                super.setup(server, world);
            }
        }.strafing(1).legs(4));
        // Climbing a scaled ladder (play-test 4, D286): at 1/2 (Gulliver's own tiny wall climbing starts below 0.3).
        // Paper (D301, D310-D312): a sheet glides a tiny while it is at least ~4x its holder (Gulliver's 0.3 threshold on
        // the item's size) and the holder can hold it (up to 8x its size); a 2x sheet is too big for a 1/8 player (inert;
        // in creative it stays in the hand, so the station sees Gulliver's ItemScale.Holding answer, not a dropped item).
        STATIONS.add(new Paper("1/8: glide holding normal paper", 184, 0, true));
        STATIONS.add(new Paper("1/8: no glide holding 1/8 paper", 192, -3, false));
        STATIONS.add(new Paper("1/8: no glide holding 1/4 paper", 200, -2, false));
        STATIONS.add(new Paper("1/8: no glide holding 2x paper (too big to hold)", 216, 1, false).inCreative());
        STATIONS.add(new Paper("1/8: glide holding 1/2 paper", 208, -1, true)); // after the creative one: back to survival
        // play-test 7: a 1/8 player's 1/8 arrow shows from the shot, stays in view and flies the server's path (D405)
        STATIONS.add(new Shot("1/8: shoot a 1/8 bow", 232, -3, "bow"));
        STATIONS.add(new Shot("1/8: shoot a 1/8 crossbow", 236, -3, "crossbow"));
        STATIONS.add(new Shot("1/8: throw a 1/8 trident", 252, -3, "trident"));
        STATIONS.add(new Stuck("1/8: a 1/8 arrow, then a normal one, stick at their sizes", 220, new int[]{-3, 0}, new float[]{1.0F, 2.0F}));
        STATIONS.add(new Command("become 1/2", "basesize 0.5 @p", 80));
        STATIONS.add(new Walk("1/2: climb a 1/2 ladder", 4.6D, FLOOR + 1, 136.5D, 60, -1, -1, w -> {
            floor(w, 136);
            BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.WEST);
            fill(w, -1, 10, 2 * (FLOOR + 1), 270, 10, 2 * (FLOOR + 1) + 7, 275, Blocks.STONE.defaultBlockState());
            fill(w, -1, 9, 2 * (FLOOR + 1), 271, 9, 2 * (FLOOR + 1) + 7, 274, ladder);
        }, s -> s.maxY > FLOOR + 2.5D ? null : "expected to climb the 1/2 ladder above y " + (FLOOR + 2.5D)));
        only();
    }

    /** GB_PLAYTEST_ONLY=a,b keeps only the stations whose name contains a or b (and the size command), for a quick look at one thing. */
    // ---- contact across scales, run by the client too (round 13, D531) -------------------------------------------

    /** Where the normal block's station ended: the x walked to, or the y fallen to. */
    private static final double[] NORMAL_CONTACT = new double[4];

    /**
     * A walk through a row of normal blocks, then of 1/2 and 2x ones: the body is held as by the normal ones, without
     * corrections. Before D531 the client didn't know of the scaled ones: it walked through at full speed and the server,
     * whose own check allows a quarter of a block a tick, let it.
     */
    private static void contactStations(int z0) {
        record Row(String name, BlockState state) {}
        Row[] rows = {new Row("cobwebs", Blocks.COBWEB.defaultBlockState()), new Row("powder snow", Blocks.POWDER_SNOW.defaultBlockState()),
                new Row("berry bushes", Blocks.SWEET_BERRY_BUSH.defaultBlockState())};
        int z = z0;
        for (int i = 0; i < rows.length; i++) {
            Row row = rows[i];
            int slot = i;
            for (int k : new int[] {0, -1, 1}) {
                int lane = z;
                z += 8;
                STATIONS.add(new Walk("contact: through " + row.name + " of lattice " + k, 0.5D, FLOOR + 1, lane + 1.0D, 30, 0, 0, w -> {
                    fill(w, 0, -2, FLOOR, lane - 2, 12, FLOOR, lane + 3, Blocks.DIRT.defaultBlockState());
                    int per = k == 1 ? 1 : k == 0 ? 2 : 4;   // blocks of the row per 2 world blocks
                    int y = (FLOOR + 1) * per / 2;
                    fill(w, k, per, y, lane * per / 2, 6 * per - 1, y, (lane + 2) * per / 2 - 1, row.state);
                }, s -> {
                    if (k == 0) {
                        NORMAL_CONTACT[slot] = s.maxX;
                        return s.maxX < 6.0D ? null : "the normal row didn't hold";
                    }
                    return Math.abs(s.maxX - NORMAL_CONTACT[slot]) < 0.35D ? null
                            : String.format(java.util.Locale.ROOT, "normal blocks let the body come to x %.4f", NORMAL_CONTACT[slot]);
                }));
            }
        }
        // as it was: the client without the scaled blocks' contact isn't held, which the stations above would report
        gulliverblocks.family.Contact.ClientCells cells = gulliverblocks.family.Contact.client;
        STATIONS.add(new Walk("contact: through cobwebs of lattice -1, the client without its contact", 0.5D, FLOOR + 1, z0 + 9.0D, 30, 0, 0,
                w -> gulliverblocks.family.Contact.client = null, s -> {
            gulliverblocks.family.Contact.client = cells;
            return s.maxX > NORMAL_CONTACT[0] + 1.0D ? null : "expected the old client to walk past x " + (NORMAL_CONTACT[0] + 1.0D);
        }));
        for (int k : new int[] {0, -1, 1}) {
            int lane = z;
            z += 8;
            STATIONS.add(new Walk("contact: sliding down honey of lattice " + k, 1.72D, FLOOR + 13, lane + 1.0D, 30, 0, 0, w -> {
                int per = k == 1 ? 1 : k == 0 ? 2 : 4;
                fill(w, 0, -2, FLOOR, lane - 2, 3, FLOOR, lane + 3, Blocks.STONE.defaultBlockState());
                fill(w, k, per, (FLOOR + 1) * per / 2, lane * per / 2, 2 * per - 1, (FLOOR + 15) * per / 2 - 1, (lane + 2) * per / 2 - 1,
                        Blocks.HONEY_BLOCK.defaultBlockState());
            }, s -> {
                double fell = s.startY - s.minY;
                if (k == 0) {
                    NORMAL_CONTACT[3] = fell;
                    return fell > 0.5D && fell < 9.0D ? null : "the normal honey didn't slow the fall: " + fell;
                }
                return Math.abs(fell - NORMAL_CONTACT[3]) < 0.5D ? null
                        : String.format(java.util.Locale.ROOT, "fell %.4f, beside normal honey %.4f", fell, NORMAL_CONTACT[3]);
            }));
        }
    }

    private static void only() {
        String only = System.getenv("GB_PLAYTEST_ONLY");
        if (only == null || only.isBlank()) return;
        String[] parts = only.split(",");
        STATIONS.removeIf(s -> {
            if (s instanceof Command) return false;
            if (s instanceof Walk w && w.baseline) return false;
            for (String part : parts) if (s.name.contains(part.trim())) return false;
            return true;
        });
    }

    /**
     * Steering a 1/8 boat (R7 entities, D380): the player is seated in a 1/8 boat on 1/8 water or on normal water,
     * holds forward, then forward and left. Passes with no vehicle or player corrections from the server, the boat
     * afloat, moved, and where the server has it.
     */
    private static final class Boat extends Station {
        final int z0;
        final boolean fine;
        boolean baseline;
        double surface, startX, startZ, minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, moved;
        int boatId = -1;

        Boat(String name, int z0, boolean fine) {
            super(name);
            this.z0 = z0;
            this.fine = fine;
        }

        Boat asBaseline() {
            baseline = true;
            return this;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            LatticeWorld w = LatticeWorld.of(world);
            floor(w, z0);
            BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
            if (fine) {
                // 1/8 water one cell deep on the world floor, 8 x 2 blocks, in a 1/8 stone rim two cells high
                int x0 = 8 * 1, x1 = 8 * 9 - 1, za = 8 * (z0 - 1), zb = 8 * (z0 + 1) - 1 + 8, y0 = 8 * (FLOOR + 1);
                for (int x = x0; x <= x1; x++)
                    for (int z = za; z <= zb; z++) {
                        boolean rim = x == x0 || x == x1 || z == za || z == zb;
                        w.place(-3, x, y0, z, rim ? stone : water, true);
                        if (rim) w.place(-3, x, y0 + 1, z, stone, true);
                    }
                surface = FLOOR + 1 + 0.125D;
            } else {
                for (int x = 0; x <= 10; x++)
                    for (int z = z0 - 2; z <= z0 + 2; z++) {
                        boolean rim = x == 0 || x == 10 || z == z0 - 2 || z == z0 + 2;
                        w.place(0, x, FLOOR + 1, z, rim ? stone : water, true);
                    }
                surface = FLOOR + 1 + 8.0D / 9.0D; // normal water's own surface, where a finer body floats (D422)
            }
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            ServerPlayer sp = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
            if (sp == null) return;
            sp.stopRiding();
            net.minecraft.world.entity.Entity boat = net.minecraft.world.entity.EntityTypes.OAK_BOAT.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (boat == null) return;
            boat.snapTo(2.5D, surface, z0 + 0.5D, -90.0F, 0.0F);
            boat.addTag(gulliverblocks.matter.Exporter.HOME + -3);
            world.addFreshEntity(boat);
            sp.teleportTo(2.5D, surface, z0 + 0.5D);
            boatId = boat.getId();
        }

        /** Ticks of driving: forward from 0, forward and left from TURN, keys up at END (counted from the boarding). */
        static final int TURN = 50, END = 80;
        int boardedAt = -1, predicted, lostAt = -1;

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            ClientFrames.vehiclesOff = baseline;
            // boarding once the client knows the boat (a passenger packet for an entity it hasn't got yet is dropped)
            MinecraftServer server = mc.getSingleplayerServer();
            if (t == 0 && server != null) server.execute(() -> {
                ServerPlayer s = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                net.minecraft.world.entity.Entity b = server.overworld().getEntity(boatId);
                if (s != null && b != null) s.startRiding(b, true, true);
            });
            net.minecraft.world.entity.Entity boat = p.getVehicle();
            if (boat == null) {
                if (boardedAt >= 0 && lostAt < 0) {
                    lostAt = t;
                    MinecraftServer srv = mc.getSingleplayerServer();
                    net.minecraft.world.entity.Entity sb = srv == null ? null : srv.overworld().getEntity(boatId);
                    GulliverBlocks.LOGGER.info("playtest boat {}: the client lost its vehicle at {} (server boat {}, its passengers {})", name, t,
                            sb == null ? null : sb.position(), sb == null ? null : sb.getPassengers());
                }
                return t >= 40;
            }
            if (boardedAt < 0) {
                boardedAt = t;
                startX = boat.getX();
                startZ = boat.getZ();
                vehicleCorrections = 0;
                corrections = 0;
            }
            int d = t - boardedAt;
            if (d % 20 == 0) trace(mc, p, boat, d);
            gulliverblocks.frame.ScaleFrame.ClientHook hook = gulliverblocks.frame.ScaleFrame.client;
            if (hook != null && hook.predictsVehicle(boat)) predicted++;
            boolean go = d < END;
            mc.options.keyUp.setDown(go);
            mc.options.keyLeft.setDown(go && d >= TURN);
            minY = Math.min(minY, boat.getY());
            maxY = Math.max(maxY, boat.getY());
            moved = Math.max(moved, Math.hypot(boat.getX() - startX, boat.getZ() - startZ));
            return !go;
        }

        /** One line of what the client and the server have of the boat (the station's diagnosis). */
        private void trace(Minecraft mc, LocalPlayer p, net.minecraft.world.entity.Entity boat, int d) {
            MinecraftServer server = mc.getSingleplayerServer();
            net.minecraft.world.entity.Entity sb = server == null ? null : server.overworld().getEntity(boatId);
            String status = "?";
            try {
                java.lang.reflect.Field f = net.minecraft.world.entity.vehicle.boat.AbstractBoat.class.getDeclaredField("status");
                f.setAccessible(true);
                status = sb == null ? "-" : String.valueOf(f.get(sb)) + "/" + f.get(boat);
            } catch (ReflectiveOperationException | RuntimeException e) {
                status = e.toString();
            }
            GulliverBlocks.LOGGER.info("playtest boat {} d={}: client {} v {} auth {} ctrl {} up {} fwd {} id {}/{} obj {} ticks {} ticking {} passenger {}; server {} v {} ctrl {} status {} rider {}",
                    name, d, boat.position(), boat.getDeltaMovement(), boat.isLocalInstanceAuthoritative(), boat.getControllingPassenger() == p,
                    mc.options.keyUp.isDown(), p.input.keyPresses.forward(), boat.getId(), boatId, System.identityHashCode(boat), boat.tickCount,
                    mc.level.isTickingEntity(boat), boat.isPassenger(),
                    sb == null ? null : sb.position(), sb == null ? null : sb.getDeltaMovement(),
                    sb == null ? null : sb.getControllingPassenger(), status, sb == null ? null : sb.getPassengers());
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            mc.options.keyLeft.setDown(false);
            net.minecraft.world.entity.Entity boat = p.getVehicle();
            // the server's boat read on the server thread: from this thread a read can land inside its frame (lattice coordinates)
            MinecraftServer srv = mc.getSingleplayerServer();
            Vec3 serverPos = null;
            if (srv != null) {
                try {
                    serverPos = srv.submit(() -> {
                        net.minecraft.world.entity.Entity b = srv.overworld().getEntity(boatId);
                        return b == null ? null : b.position();
                    }).get(2L, java.util.concurrent.TimeUnit.SECONDS);
                } catch (Exception e) {
                    serverPos = null;
                }
            }
            double diff = boat == null || serverPos == null ? Double.NaN : boat.position().distanceTo(serverPos);
            String detail = String.format(java.util.Locale.ROOT,
                    "boarded at %d, predicted %d ticks, %d vehicle corrections, %d player corrections, moved %.4f, y %.4f..%.4f (surface %.4f), client-server %.6f, boat width %.4f",
                    boardedAt, predicted, vehicleCorrections, corrections, moved, minY, maxY, surface, diff, boat == null ? Double.NaN : boat.getBbWidth());
            ClientFrames.vehiclesOff = false;
            MinecraftServer server = mc.getSingleplayerServer();
            if (server != null) server.execute(() -> {
                ServerPlayer s = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                if (s != null) s.stopRiding();
                net.minecraft.world.entity.Entity b = server.overworld().getEntity(boatId);
                if (b != null) b.discard();
            });
            if (baseline) {
                GulliverBlocks.LOGGER.info("playtest baseline (vehicle unpredicted) {}: {}", name, detail);
                return;
            }
            boolean afloat = minY > surface - 0.1D && maxY < surface + 0.1D;
            boolean ok = boat != null && boardedAt >= 0 && predicted > 0 && vehicleCorrections == 0 && corrections == 0 && afloat && moved > 0.5D && diff < 0.02D;
            check(ok, name + ": " + detail);
        }
    }


    // ------------------------------------------------------------------ round 12 boats (play-test 8, D438-D441)

    /** The x of the vehicle in the round-12 boat stations (lane z + 0.5). */
    private static final double VX = 10.5D;

    /** A vehicle of lattice k made on the server for a station, on the floor or water at (VX, y, z); its id, the client's too. */
    private static int vehicle(ServerLevel world, boolean cart, int k, double y, double z) {
        net.minecraft.world.entity.Entity e = (cart ? net.minecraft.world.entity.EntityTypes.MINECART : net.minecraft.world.entity.EntityTypes.OAK_BOAT)
                .create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (e == null) return -1;
        e.snapTo(VX, y, z, -90.0F, 0.0F);
        if (k != 0) e.addTag(gulliverblocks.matter.Exporter.HOME + k);
        world.addFreshEntity(e);
        e.refreshDimensions();
        return e.getId();
    }

    /** Half the width of a vehicle of lattice k. */
    private static double half(boolean cart, int k) {
        return Math.scalb(cart ? 0.98D : 1.375D, k) / 2.0D;
    }

    private static @Nullable ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
    }

    /** Ends a vehicle station on the server: the player gets off, the vehicle goes. */
    private static void dropVehicle(Minecraft mc, int id) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            ServerPlayer s = player(server);
            if (s != null) s.stopRiding();
            net.minecraft.world.entity.Entity v = server.overworld().getEntity(id);
            if (v != null) v.discard();
        });
    }

    /** What the server has of a station's vehicle, read on the server thread (a read from this thread can land inside its frame). */
    private static String serverVehicle(Minecraft mc, int id) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null) return "no server";
        try {
            return srv.submit(() -> {
                net.minecraft.world.entity.Entity v = srv.overworld().getEntity(id);
                ServerPlayer s = player(srv);
                return v == null ? "server: no vehicle" : String.format(java.util.Locale.ROOT, "server: vehicle at (%.4f, %.4f, %.4f) width %.4f, player riding %s",
                        v.getX(), v.getY(), v.getZ(), v.getBbWidth(), s != null && s.getVehicle() == v);
            }).get(2L, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return "server: " + e;
        }
    }

    private static void look(LocalPlayer p, Vec3 target) {
        Vec3 d = target.subtract(p.getEyePosition());
        float yaw = (float) (Math.atan2(-d.x, d.z) * 180.0D / Math.PI), pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0D / Math.PI);
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
    }

    /**
     * Clicking a boat or a minecart (D438): the player stands half its own height from the vehicle, aims at it and
     * clicks the use key once. A vehicle of the player's own size or bigger seats it; a smaller one doesn't, and the
     * client never shows the player in it (no predicted boarding).
     */
    private static final class Board extends Station {
        final int lane, k;
        final boolean cart, want;
        int id = -1, rodeAt = -1;
        boolean aimed;
        String aim = "";

        /** How far the player stands from the vehicle, in its own blocks. */
        double gap = 0.5D;

        /** Stands on a block of its own: the lane is too short for a giant that far off. */
        boolean air;

        Board onAir() {
            air = true;
            return this;
        }

        Board from(double blocks) {
            gap = blocks;
            return this;
        }

        Board(String name, int lane, boolean cart, int k, boolean want) {
            super(name);
            this.lane = lane;
            this.cart = cart;
            this.k = k;
            this.want = want;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), lane);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            ServerPlayer sp = player(server);
            if (sp == null) return;
            sp.stopRiding();
            id = vehicle(world, cart, k, FLOOR + 1, lane + 0.5D);
            double size = gulliverblocks.api.Bodies.size(sp);
            double px = VX - half(cart, k) - sp.getBbWidth() / 2.0D - gap * size;
            if (air) for (int x = (int) Math.floor(px) - 4; x <= px + 4; x++)
                for (int z = lane - 3; z <= lane + 4; z++) LatticeWorld.of(world).place(0, x, FLOOR, z, Blocks.STONE.defaultBlockState(), true);
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f -90 0", px, FLOOR + 1, lane + 0.5D));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            net.minecraft.world.entity.Entity v = mc.level == null ? null : mc.level.getEntity(id);
            if (p.getVehicle() != null && rodeAt < 0) rodeAt = t;
            if (v != null && t <= 12) look(p, v.getBoundingBox().getCenter());
            if (t == 12) {
                aimed = v != null && mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult eh && eh.getEntity() == v;
                aim = describe(mc) + (v == null ? ", the client has no vehicle" : String.format(java.util.Locale.ROOT, ", vehicle width %.4f", v.getBbWidth()));
                KeyMapping.click(mc.options.keyUse.getDefaultKey());
            }
            return t >= 45;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            boolean rides = p.getVehicle() != null && p.getVehicle().getId() == id;
            String server = serverVehicle(mc, id);
            boolean serverRides = server.endsWith("riding true");
            // refused: the client never showed the player in a vehicle (nothing predicted), the server didn't seat it
            boolean ok = aimed && rides == want && serverRides == want && (want || rodeAt < 0);
            check(ok, name + ": " + (rides ? "riding" : "not riding") + (rodeAt >= 0 ? " (seated on the client at tick " + rodeAt + ")" : "")
                    + "; aim " + aim + "; " + server + "; size " + gulliverblocks.api.Bodies.size(p));
            dropVehicle(mc, id);
        }
    }

    /**
     * Clicking a living mount (D438, D468): the player stands beside it, aims at it and clicks the use key once with an
     * empty hand. One of its own size or bigger seats it and the arm swings (vanilla); a smaller one does neither, on the
     * server or on the client. Sized by Gulliver's command.
     */
    private static final class Mount extends Station {
        static final int SIZE_AT = 0, CLICK = 40;
        final int lane;
        final String type;
        final double size, half;
        final boolean want;
        int id = -1, rodeAt = -1, swungAt = -1;
        boolean aimed, ready;
        /** Ridden on over a step of its own size (round 13, D534): how far, how high, how often the server put it back. */
        boolean steered;
        int predicted;
        @Nullable Vec3 from, last;
        double high;

        /** Seated, the player steers it forward for three seconds. */
        Mount steered() {
            steered = true;
            return this;
        }
        String aim = "";

        Mount(String name, int lane, String type, double size, double half, boolean want) {
            super(name);
            this.lane = lane;
            this.type = type;
            this.size = size;
            this.half = half;
            this.want = want;
        }

        /** Saddle or harness of the animal's own size, once it has it (a normal one falls off a 1/8 animal, D313). */
        private void gear(MinecraftServer server, net.minecraft.world.entity.Mob m) {
            int k = (int) Math.round(Math.log(size) / Math.log(2.0D));
            if (m instanceof net.minecraft.world.entity.animal.equine.AbstractHorse h && steered) {
                h.setTamed(true);
                // horses are born with a speed of their own, up to three times another's
                h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.225D);
            }
            if (type.equals("pig") || type.equals("strider") || steered) {
                //#if MC >= 1.21.2
                m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, gulliverblocks.api.ItemScale.with(new ItemStack(Items.SADDLE), k));
                //#elif MC >= 1.20.5
                //$$ ((net.minecraft.world.entity.Saddleable) m).equipSaddle(new ItemStack(Items.SADDLE), null);
                //#else
                //$$ ((net.minecraft.world.entity.Saddleable) m).equipSaddle(null);
                //#endif
            }
            if (type.equals("happy_ghast"))
                command(server, "item replace entity @e[tag=gbmount] armor.body with minecraft:white_harness[lilliput_unbound:scale=" + k + "]");
        }

        /** Whether the client sees an animal a click asks to ride: saddled, harnessed or tame where it must be. */
        private boolean ready(net.minecraft.world.entity.Mob m) {
            //#if MC >= 1.21.10
            if (type.equals("happy_ghast")) return m.isWearingBodyArmor();
            //#endif
            //#if MC >= 1.21.11
            if (type.equals("nautilus")) return ((net.minecraft.world.entity.TamableAnimal) m).isTame();
            //#endif
            //#if MC >= 1.21.2
            if (type.equals("pig") || type.equals("strider")) return m.isSaddled();
            //#else
            //$$ if (type.equals("pig") || type.equals("strider")) return ((net.minecraft.world.entity.Saddleable) m).isSaddled();
            //#endif
            return true;
        }

        private net.minecraft.world.entity.@Nullable Mob create(ServerLevel world) {
            return switch (type) {
                case "pig" -> net.minecraft.world.entity.EntityTypes.PIG.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                case "strider" -> net.minecraft.world.entity.EntityTypes.STRIDER.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                case "horse" -> net.minecraft.world.entity.EntityTypes.HORSE.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                case "camel" -> net.minecraft.world.entity.EntityTypes.CAMEL.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                //#if MC >= 1.21.10
                case "happy_ghast" -> net.minecraft.world.entity.EntityTypes.HAPPY_GHAST.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                //#endif
                //#if MC >= 1.21.11
                case "nautilus" -> net.minecraft.world.entity.EntityTypes.NAUTILUS.create(world, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                //#endif
                default -> null;
            };
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), lane);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            ServerPlayer sp = player(server);
            if (sp != null) sp.stopRiding();
            if (steered) {
                // a step one block of the mount's size high, 2 of them ahead, wide enough to ride on over
                int k = (int) Math.round(Math.log(size) / Math.log(2.0D));
                int x0 = (int) Math.ceil((VX + 2.0D * size) / size), zc = (int) Math.floor((lane + 0.5D) / size);
                fill(LatticeWorld.of(world), k, x0, (int) Math.round((FLOOR + 1) / size), zc - 2, x0 + 15, (int) Math.round((FLOOR + 1) / size), zc + 2,
                        Blocks.STONE.defaultBlockState());
            }
            net.minecraft.world.entity.Mob m = create(world);
            if (m == null) return;
            m.snapTo(VX, FLOOR + 1, lane + 0.5D, -90.0F, 0.0F);
            m.setNoAi(true);
            m.addTag("gbmount");
            //#if MC >= 1.21.11
            if (m instanceof net.minecraft.world.entity.TamableAnimal t && type.equals("nautilus")) t.setTame(true, true);
            //#endif
            world.addFreshEntity(m);
            id = m.getId();
            beside(server);
        }

        /** The player beside the mount, within its own reach. */
        private void beside(MinecraftServer server) {
            double gap = 0.8D * (steered ? Math.min(1.0D, size) : 1.0D);
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f -90 0", VX - half - gap, FLOOR + 1, lane + 0.5D));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            net.minecraft.world.entity.Entity v = mc.level == null ? null : mc.level.getEntity(id);
            MinecraftServer server = mc.getSingleplayerServer();
            // once more when the mount has its size: the normal one it was born as has pushed a 1/8 rider away
            if (steered && t == 15 && server != null) server.execute(() -> beside(server));
            if (t == SIZE_AT && server != null) server.execute(() -> {
                if (size != 1.0D) command(server, "gulliver size @e[tag=gbmount] " + size);
                if (server.overworld().getEntity(id) instanceof net.minecraft.world.entity.Mob m) gear(server, m);
            });
            if (p.getVehicle() != null && rodeAt < 0) rodeAt = t;
            if (t > CLICK && p.isSwinging() && swungAt < 0) swungAt = t;
            if (v != null && t <= CLICK) look(p, v.getBoundingBox().getCenter());
            if (t == CLICK) {
                aimed = v != null && mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult eh && eh.getEntity() == v;
                ready = v instanceof net.minecraft.world.entity.Mob m && ready(m);
                aim = describe(mc) + (v == null ? ", the client has no mount" : String.format(java.util.Locale.ROOT, ", mount size %.4f, arm %s",
                        gulliverblocks.api.Bodies.size(v), p.isSwinging() ? "already swinging" : "still"));
                KeyMapping.click(mc.options.keyUse.getDefaultKey());
            }
            return steered ? steer(mc, p, v, server, t - CLICK - 30) : t >= CLICK + 30;
        }

        private boolean steer(Minecraft mc, LocalPlayer p, net.minecraft.world.entity.@Nullable Entity v, @Nullable MinecraftServer server, int d) {
            if (d == -15 && server != null) server.execute(() -> {
                if (server.overworld().getEntity(id) instanceof net.minecraft.world.entity.Mob m) m.setNoAi(false);
            });
            if (d < 0 || v == null || v != p.getVehicle()) return d >= 0;
            if (d == 0) {
                vehicleCorrections = corrections = 0;
                from = v.position();
                high = v.getY();
            }
            gulliverblocks.frame.ScaleFrame.ClientHook hook = gulliverblocks.frame.ScaleFrame.client;
            if (hook != null && hook.predictsVehicle(v)) predicted++;
            last = v.position();
            high = Math.max(high, v.getY());
            p.setYRot(-90.0F);
            p.setXRot(0.0F);
            // over the step and no further: the lane ends, and below it is the void
            mc.options.keyUp.setDown(d < 60 && last.subtract(from).horizontalDistance() < 6.0D * size);
            return d >= 75;
        }

        private void judgeSteered(Minecraft mc) {
            double moved = from == null || last == null ? 0.0D : last.subtract(from).horizontalDistance();
            String server = serverVehicle(mc, id);
            boolean ok = moved > 3.0D * size && moved < 12.0D * size && Math.abs(high - (FLOOR + 1 + size)) < 0.01D * size && predicted > 60 && vehicleCorrections == 0 && corrections == 0
                    && server.endsWith("riding true");
            check(ok, String.format(java.util.Locale.ROOT, "%s: moved %.4f (%.2f of its blocks), up to y %.4f, predicted %d ticks, %d vehicle corrections, %d player corrections; %s; aim %s",
                    name, moved, moved / size, high, predicted, vehicleCorrections, corrections, server, aim));
            dropVehicle(mc, id);
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            if (steered) {
                judgeSteered(mc);
                return;
            }
            boolean rides = p.getVehicle() != null && p.getVehicle().getId() == id;
            String server = serverVehicle(mc, id);
            boolean serverRides = server.endsWith("riding true"), swung = swungAt >= 0;
            // not geared up, the click would ask for no ride and the station would prove nothing
            boolean ok = aimed && ready && rides == want && serverRides == want && swung == want && (want || rodeAt < 0);
            check(ok, name + ": " + (ready ? "" : "NOT A MOUNT on the client (no saddle, harness or owner); ") + (rides ? "riding" : "not riding") + (rodeAt >= 0 ? " (seated on the client at tick " + rodeAt + ")" : "")
                    + ", the arm " + (swung ? "swung at tick " + swungAt : "stayed still") + "; aim " + aim + "; " + server);
            dropVehicle(mc, id);
        }
    }

    /**
     * A player beside a boat of another size (D440): standing 0.1 from its box it isn't pushed off (the boat's push
     * zone is 0.2 of the smaller body's blocks around the box: 0.025 at 1/8); walking into it, it gets up to the box
     * the boat is drawn with (or steps onto or over it). On land or on water.
     */
    private static final class Near extends Station {
        final int lane, k;
        final boolean water, walk;
        int id = -1, corr0, arrived = -1;
        double px, minGap = Double.POSITIVE_INFINITY, maxGap = Double.NEGATIVE_INFINITY, drift, size = 1.0D;
        String boatBox = "";

        Near(String name, int lane, int k, boolean water, boolean walk) {
            super(name);
            this.lane = lane;
            this.k = k;
            this.water = water;
            this.walk = walk;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            LatticeWorld w = LatticeWorld.of(world);
            floor(w, lane);
            if (water) pool(w, lane);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            ServerPlayer sp = player(server);
            if (sp != null) sp.stopRiding();
            id = vehicle(world, false, k, water ? FLOOR + 2 : FLOOR + 1, lane + 0.5D);
            // waits in the lane while the boat comes to rest (its chunk loaded and ticking, the client tracking it)
            command(server, String.format(java.util.Locale.ROOT, "tp @p 3.0 %d %.1f -90 0", FLOOR + 1, lane + 0.5D));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            net.minecraft.world.entity.Entity v = mc.level == null ? null : mc.level.getEntity(id);
            MinecraftServer server = mc.getSingleplayerServer();
            if (t == 0 && server != null && v != null) {
                // placed now, beside the boat where the client has it (the boat had the settle to come to rest)
                size = gulliverblocks.api.Bodies.size(p);
                double gap = walk ? 0.8D * size : 0.1D;
                px = v.getBoundingBox().minX - gap - p.getBbWidth() / 2.0D;
                double x = px;
                server.execute(() -> command(server, String.format(java.util.Locale.ROOT, "tp @p %.5f %d %.4f -90 0", x, FLOOR + 1, lane + 0.5D)));
            }
            p.setYRot(-90.0F);
            p.setXRot(0.0F);
            // measured from the tick the teleport arrives
            if (arrived < 0) {
                if (t > 0 && Math.abs(p.getX() - px) < 1.0E-4D) {
                    arrived = t;
                    corr0 = corrections;
                } else {
                    return t >= 40;
                }
            }
            int d = t - arrived;
            boolean go = walk && d < (size < 0.5D ? 50 : 30);
            mc.options.keyUp.setDown(go);
            if (v != null) {
                double gap = v.getBoundingBox().minX - p.getBoundingBox().maxX;
                minGap = Math.min(minGap, gap);
                maxGap = Math.max(maxGap, gap);
                drift = Math.max(drift, Math.abs(p.getX() - px));
                boatBox = String.format(java.util.Locale.ROOT, "boat box x %.4f..%.4f y %.4f..%.4f", v.getBoundingBox().minX, v.getBoundingBox().maxX,
                        v.getBoundingBox().minY, v.getBoundingBox().maxY);
            }
            return d >= (walk ? (size < 0.5D ? 60 : 40) : 30);
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            int corr = corrections - corr0;
            String detail = String.format(java.util.Locale.ROOT, "gap to the boat's box %.4f..%.4f, moved up to %.4f from x %.4f (arrived at tick %d), %d corrections; %s; %s; player size %.4f",
                    minGap, maxGap, drift, px, arrived, corr, boatBox, serverVehicle(mc, id), size);
            boolean ok;
            if (walk) {
                // walking into it: up to the drawn box (touching, within 2 % of the player's own size), or onto or over it
                ok = arrived >= 0 && minGap < 0.02D * size && corr == 0;
            } else {
                // standing outside its push zone: not moved
                ok = arrived >= 0 && drift < 1.0E-3D && corr == 0;
            }
            check(ok, name + ": " + detail);
            dropVehicle(mc, id);
        }
    }

    /** Normal water one block deep in a stone rim on the floor, x 0..14, z lane - 2 .. lane + 2. */
    private static void pool(LatticeWorld w, int lane) {
        BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        for (int x = 0; x <= 14; x++)
            for (int z = lane - 2; z <= lane + 2; z++) {
                boolean rim = x == 0 || x == 14 || z == lane - 2 || z == lane + 2;
                w.place(0, x, FLOOR + 1, z, rim ? stone : water, true);
            }
    }

    /** 1/8 water one cell deep on the floor in a 1/8 stone rim two cells high, world x 8..12, z lane - 1 .. lane + 1. */
    private static void finePool(LatticeWorld w, int lane) {
        BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        int x0 = 8 * 8, x1 = 8 * 13 - 1, za = 8 * (lane - 1), zb = 8 * (lane + 2) - 1, y0 = 8 * (FLOOR + 1);
        for (int x = x0; x <= x1; x++)
            for (int z = za; z <= zb; z++) {
                boolean rim = x == x0 || x == x1 || z == za || z == zb;
                w.place(-3, x, y0, z, rim ? stone : water, true);
                if (rim) w.place(-3, x, y0 + 1, z, stone, true);
            }
    }

    /**
     * Standing on a boat of another size (D440, play-test 8: "jumping onto a scaled boat jitters and gets stuck on it"):
     * the player walks (jumping) onto the boat, or is put on top of it, on land or on water, and stands there for 40
     * ticks with no server correction, its height and place unchanged.
     */
    private static final class OnTop extends Station {
        final int lane, k;
        final boolean get;
        /** 0 land, 1 normal water, 2 1/8 water. */
        final int water;
        int id = -1, landedAt = -1, corr0, corr;
        double top, minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, x0 = Double.NaN, z0, drift, size = 1.0D;
        double boatMin = Double.POSITIVE_INFINITY, boatMax = Double.NEGATIVE_INFINITY;
        String trace = "";
        final StringBuilder stand = new StringBuilder();
        /** The client sees the boat rise by 1/4096 of a block a tick, twenty times, as a boat still settling on the water does (D469). */
        boolean rise;

        OnTop rising() {
            rise = true;
            return this;
        }

        OnTop(String name, int lane, int k, boolean get) {
            this(name, lane, k, get, 0);
        }

        OnTop(String name, int lane, int k, boolean get, int water) {
            super(name);
            this.lane = lane;
            this.k = k;
            this.get = get;
            this.water = water;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            LatticeWorld w = LatticeWorld.of(world);
            floor(w, lane);
            if (water == 1) pool(w, lane);
            if (water == 2) finePool(w, lane);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            ServerPlayer sp = player(server);
            if (sp != null) sp.stopRiding();
            id = vehicle(world, false, k, water == 1 ? FLOOR + 2 : water == 2 ? FLOOR + 1.125D : FLOOR + 1, lane + 0.5D);
            // waits in the lane while the boat comes to rest (its chunk loaded and ticking, the client tracking it)
            command(server, String.format(java.util.Locale.ROOT, "tp @p 3.0 %d %.1f -90 0", FLOOR + 1, lane + 0.5D));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            net.minecraft.world.entity.Entity v = mc.level == null ? null : mc.level.getEntity(id);
            MinecraftServer server = mc.getSingleplayerServer();
            if (v == null) return t >= 20;
            AABB b = v.getBoundingBox();
            if (t == 0 && server != null) {
                size = gulliverblocks.api.Bodies.size(p);
                double px = get ? b.minX - 0.8D * size - p.getBbWidth() / 2.0D : VX;
                // put just above its top (a hundredth of the player's height), to land on it
                double py = get ? FLOOR + 1 : b.maxY + 0.018D * size;
                server.execute(() -> command(server, String.format(java.util.Locale.ROOT, "tp @p %.5f %.5f %.4f -90 0", px, py, lane + 0.5D)));
            }
            p.setYRot(-90.0F);
            p.setXRot(0.0F);
            if (t < 6) {
                java.util.List<VoxelShape> es = p.level().getEntityCollisions(p, p.getBoundingBox().expandTowards(0.0D, -0.08D, 0.0D));
                double cy = net.minecraft.world.entity.Entity.collideBoundingBox(p, new Vec3(0.0D, -0.0784D, 0.0D), p.getBoundingBox(), p.level(), es).y;
                trace += String.format(java.util.Locale.ROOT, " t%d (%.5f, %.5f, %.5f) %s v %.5f c%d%s box y %.5f..%.5f z %.4f..%.4f shapes %d collide %.5f level %s bb-y %.6f phys %s;", t, p.getX(), p.getY(), p.getZ(),
                        p.onGround() ? "ground" : "air", p.getDeltaMovement().y, corrections, p.isInWater() ? " wet" : "", b.minY, b.maxY, b.minZ, b.maxZ, es.size(), cy,
                        p.level().getClass().getSimpleName(), p.getBoundingBox().minY - p.getY(), !p.noPhysics);
                return false;
            }
            top = b.maxY;
            boolean onTop = p.onGround() && Math.abs(p.getY() - top) < 1.0E-3D && p.getX() > b.minX && p.getX() < b.maxX;
            if (landedAt < 0) {
                // sneaking, as a person getting onto a small boat would: it keeps the player from walking off the far side
                mc.options.keyUp.setDown(get && !onTop);
                mc.options.keyJump.setDown(get && !onTop);
                mc.options.keyShift.setDown(get);
                if (onTop) {
                    landedAt = t;
                    mc.options.keyUp.setDown(false);
                    mc.options.keyJump.setDown(false);
                }
                if (t % 5 == 0 || t < 16) trace += String.format(java.util.Locale.ROOT, " t%d (%.3f, %.5f) %s v %.5f c%d%s top %.5f;", t, p.getX(), p.getY(),
                        p.onGround() ? "ground" : "air", p.getDeltaMovement().y, corrections, p.isInWater() ? " wet" : "", b.maxY);
                return t >= 90;
            }
            // the first ticks after landing settle the step's momentum; then 40 ticks standing
            if (t == landedAt + 8) {
                corr0 = corrections;
                x0 = p.getX();
                z0 = p.getZ();
            }
            if (t >= landedAt + 8) {
                minY = Math.min(minY, p.getY());
                maxY = Math.max(maxY, p.getY());
                drift = Math.max(drift, Math.hypot(p.getX() - x0, p.getZ() - z0));
                corr = corrections - corr0;
                boatMin = Math.min(boatMin, b.maxY);
                boatMax = Math.max(boatMax, b.maxY);
                if (t < landedAt + 28) stand.append(String.format(java.util.Locale.ROOT, " %.5f/%+.5f%s", b.maxY, p.getY() - b.maxY, p.onGround() ? "" : "a"));
            } else {
                stand.append(String.format(java.util.Locale.ROOT, " [x %.4f y %+.5f%s]", p.getX(), p.getY() - b.maxY, p.onGround() ? "" : "a"));
            }
            if (rise && t >= landedAt + 10 && t < landedAt + 30) v.setPos(v.getX(), v.getY() + 1.0D / 4096.0D, v.getZ());
            if (t == landedAt + 48) mc.options.keyShift.setDown(false);
            return t >= landedAt + 48;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            mc.options.keyShift.setDown(false);
            net.minecraft.world.entity.Entity v = mc.level == null ? null : mc.level.getEntity(id);
            boolean still = landedAt >= 0 && v != null && Math.abs(p.getY() - v.getBoundingBox().maxY) < 1.0E-3D;
            // a body standing still on a resting boat: no correction, no height or place change beyond a thousandth of the
            // bigger of the two (a normal boat's last settling reaches clients in vanilla's steps) and the boat's own rise or fall
            double tol = Math.max(size, Math.scalb(1.0D, k)), boatMoved = boatMax - boatMin;
            // the rising boat must really have risen: eight steps at least (the server's regular position update ends the rise at 13 or so)
            boolean ok = still && corr == 0 && maxY - minY < 1.0E-3D * tol + boatMoved && drift < 0.01D * size && (!rise || boatMoved > 8.0D / 4096.0D);
            check(ok, name + ": " + (landedAt < 0 ? "never got on top (" + trace + ")" : String.format(java.util.Locale.ROOT,
                    "on top at tick %d, then y %.5f..%.5f (top %.5f, the boat's top %.5f..%.5f), moved %.4f, %d corrections, still on top %s; top/player-top:%s",
                    landedAt, minY, maxY, top, boatMin, boatMax, drift, corr, still, stand))
                    + "; " + serverVehicle(mc, id) + "; player size " + size);
            dropVehicle(mc, id);
        }
    }

    /**
     * Placing a scaled block with the use key on the top of a world block (D282): the arm swings, the place
     * sound plays on the placer's client, the block appears at its scale, and no normal-size block ever does.
     */
    /** One click of the use key with a scaled item that casts its own ray (buckets, lily pads): its block appears in its lattice. */
    private static final class Pour extends Station {
        final String item;
        final Vec3 aim;
        final Cell expect;
        final double standX, standZ;
        final net.minecraft.world.level.block.Block block;
        int shownAt = -1;

        Pour(String name, String item, Vec3 aim, Cell expect, double standX, double standZ, net.minecraft.world.level.block.Block block) {
            super(name);
            this.item = item;
            this.aim = aim;
            this.expect = expect;
            this.standX = standX;
            this.standZ = standZ;
            this.block = block;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), (int) Math.floor(standZ));
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            command(server, "item replace entity @p weapon.mainhand with minecraft:" + item + "[lilliput_unbound:scale=" + expect.k() + "] 1");
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f", standX, FLOOR + 1, standZ));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            look(p, aim);
            if (t == 5) KeyMapping.click(mc.options.keyUse.getDefaultKey());
            LatticeTargeting.Where w = LatticeTargeting.where(expect);
            if (t > 5 && shownAt < 0 && w != null && w.state().is(block)) shownAt = t - 5;
            return t >= 30;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            LatticeTargeting.Where w = LatticeTargeting.where(expect);
            check(shownAt >= 0, name + ": shown " + shownAt + " ticks after the click, the cell has " + (w == null ? null : w.state()) + ", hand " + p.getMainHandItem());
        }
    }

    private static final class Place extends Station {
        final Vec3 aim;
        final Cell expect;
        final double standX, standZ;
        int sounds0, swingTicks;
        boolean normalSeen, placed;
        /** Ticks from each click until the client shows the block (play-test 4: the first one in a fresh area came late). */
        int placedAt = -1, placed2At = -1;
        static final int SECOND = 25;

        Place(String name, Vec3 aim, Cell expect, double standX, double standZ) {
            super(name);
            this.aim = aim;
            this.expect = expect;
            this.standX = standX;
            this.standZ = standZ;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), (int) Math.floor(standZ));
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            command(server, "item replace entity @p weapon.mainhand with minecraft:dirt[lilliput_unbound:scale=" + expect.k() + "] 8");
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f", standX, FLOOR + 1, standZ));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            Vec3 d = aim.subtract(p.getEyePosition());
            float yaw = (float) (Math.atan2(-d.x, d.z) * 180.0D / Math.PI), pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0D / Math.PI);
            p.setYRot(yaw);
            p.setXRot(pitch);
            p.yRotO = yaw;
            p.xRotO = pitch;
            if (t == 3) {
                sounds0 = LatticeHandsClient.placeSounds;
                KeyMapping.click(mc.options.keyUse.getDefaultKey());
            }
            if (t > 3 && p.isSwinging()) swingTicks++;
            net.minecraft.core.BlockPos world = net.minecraft.core.BlockPos.containing(aim.x, aim.y + 0.01D, aim.z);
            if (t > 3 && mc.level.getBlockState(world).is(Blocks.DIRT)) normalSeen = true;
            LatticeTargeting.Where w = LatticeTargeting.where(expect);
            if (w != null && w.state().is(Blocks.DIRT)) {
                placed = true;
                if (placedAt < 0) placedAt = t - 3;
            }
            // a second one on top of the first: the area isn't fresh any more
            if (t == SECOND) KeyMapping.click(mc.options.keyUse.getDefaultKey());
            for (Cell c : new Cell[]{new Cell(expect.k(), expect.x(), expect.y() + 1, expect.z()), new Cell(expect.k(), expect.x() - 1, expect.y(), expect.z())}) {
                LatticeTargeting.Where w2 = LatticeTargeting.where(c);
                if (t > SECOND && placed2At < 0 && w2 != null && w2.state().is(Blocks.DIRT)) placed2At = t - SECOND;
            }
            return t >= 50;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            int sounds = LatticeHandsClient.placeSounds - sounds0;
            // the first block of a fresh area shows as soon as any other (D290)
            boolean ok = placed && !normalSeen && swingTicks > 0 && sounds == 2 && placed2At >= 0 && placedAt <= placed2At + 1;
            check(ok, String.format(java.util.Locale.ROOT, "%s: scaled dirt placed %s, a normal dirt seen %s, swung %d ticks, %d place sounds;"
                            + " the first showed %d ticks after its click, a second one %d ticks after its click",
                    name, placed, normalSeen, swingTicks, sounds, placedAt, placed2At));
        }
    }

    /** Opening a lattice chest with the use key: the lid opens, stays open while the menu is, and closes after (D280). */
    private static final class ChestLid extends Station {
        final Cell chest;
        final double standX, standZ;
        float openAt30 = -1.0F, closedAt = -1.0F;
        boolean menuOpen;

        ChestLid(String name, Cell chest, double standX, double standZ) {
            super(name);
            this.chest = chest;
            this.standX = standX;
            this.standZ = standZ;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), 112);
            LatticeWorld.of(world).place(chest.k(), chest.x(), chest.y(), chest.z(), Blocks.CHEST.defaultBlockState(), true);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f", standX, FLOOR + 1, standZ));
        }

        private float openness() {
            LatticeTargeting.Where w = LatticeTargeting.where(chest);
            return w != null && w.level().getBlockEntity(w.pos()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity c ? c.getOpenNess(1.0F) : -1.0F;
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            double s = Math.scalb(1.0D, chest.k());
            Vec3 c = new Vec3((chest.x() + 0.5D) * s, (chest.y() + 0.5D) * s, (chest.z() + 0.5D) * s);
            Vec3 d = c.subtract(p.getEyePosition());
            float yaw = (float) (Math.atan2(-d.x, d.z) * 180.0D / Math.PI), pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0D / Math.PI);
            p.setYRot(yaw);
            p.setXRot(pitch);
            p.yRotO = yaw;
            p.xRotO = pitch;
            if (t == 3) KeyMapping.click(mc.options.keyUse.getDefaultKey());
            if (t == 10) menuOpen = p.containerMenu != p.inventoryMenu;
            if (t == 40) openAt30 = openness();
            if (t == 41) p.closeContainer();
            if (t == 70) closedAt = openness();
            return t >= 70;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            boolean ok = menuOpen && openAt30 > 0.9F && closedAt >= 0.0F && closedAt < 0.1F;
            check(ok, String.format(java.util.Locale.ROOT, "%s: menu open %s, lid %.2f open 37 ticks after opening, %.2f 29 ticks after closing",
                    name, menuOpen, openAt30, closedAt));
        }
    }

    static String describe(Minecraft mc) {
        net.minecraft.world.phys.HitResult h = mc.hitResult;
        if (h == null) return "no hit";
        if (h instanceof LatticeBlockHitResult l) return "lattice " + l.cell() + " face " + l.getDirection();
        if (h instanceof net.minecraft.world.phys.BlockHitResult b)
            return h.getType() + " world " + b.getBlockPos() + " " + (mc.level == null ? "" : mc.level.getBlockState(b.getBlockPos()).getBlock());
        return h.getType() + " " + h.getClass().getSimpleName();
    }

    /**
     * Right-clicking a lattice chest from up close (play-test 4: "really close it's difficult to open, you have
     * to click multiple times"): from each of several places right beside, diagonal to and on top of the chest
     * one click of the use key must open its menu.
     */
    private static final class UseClose extends Station {
        final Cell chest;
        final @Nullable String held;
        final int lane;
        static final int SPOTS = 7, EACH = 30;
        final StringBuilder log = new StringBuilder();
        int opened;

        UseClose(String name, Cell chest, int lane, @Nullable String held) {
            super(name);
            this.chest = chest;
            this.lane = lane;
            this.held = held;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), lane);
            LatticeWorld.of(world).place(chest.k(), chest.x(), chest.y(), chest.z(), Blocks.CHEST.defaultBlockState(), true);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            if (held != null) command(server, "item replace entity @p weapon.mainhand with " + held);
            double s = Math.scalb(1.0D, chest.k());
            command(server, String.format(java.util.Locale.ROOT, "tp @p %.4f %d %.4f", chest.x() * s - 1.0D, FLOOR + 1, (chest.z() + 0.5D) * s));
        }

        /** Where to stand (x, y, z) and what to look at (x, y, z) for spot i; b = the chest's size, hw = half the body's width. */
        private double[] spot(int i, double hw) {
            double b = Math.scalb(1.0D, chest.k());
            double x0 = chest.x() * b, y0 = chest.y() * b, z0 = chest.z() * b, cx = x0 + b / 2, cy = y0 + b / 2, cz = z0 + b / 2;
            double gap = 0.02D * b, in = b / 16.0D; // the chest's shape is a sixteenth in from its cell
            return switch (i) {
                case 0 -> new double[]{x0 + in - hw - gap, y0, cz, cx, cy, cz};                       // touching its west side, looking at the centre
                case 1 -> new double[]{x0 + in - hw - gap, y0, cz, cx, y0 + b * 0.874D, cz};          // the same, looking down on the lid
                case 2 -> new double[]{x0 + in - hw - gap, y0, z0 + in - hw - gap, cx, cy, cz};       // touching its corner
                case 3 -> new double[]{cx, y0 + b, cz, cx, y0 + b * 0.5D, cz};                        // standing on it, looking straight down
                case 4 -> new double[]{x0 - hw - b, y0, cz, cx, cy, cz};                              // one of its blocks away
                case 5 -> new double[]{x0 + in - hw - gap, y0, z0 + b * 0.2D, x0 + in, y0 + b * 0.3D, cz}; // touching, looking at its side face low
                default -> new double[]{x0 - hw - 3.0D * b, y0, cz, cx, cy, cz};                      // three of its blocks away
            };
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            int i = t / EACH, u = t % EACH;
            if (i >= SPOTS) return true;
            double[] at = spot(i, p.getBbWidth() / 2.0D);
            MinecraftServer server = mc.getSingleplayerServer();
            if (u == 0 && server != null) server.execute(() -> command(server, String.format(java.util.Locale.ROOT, "tp @p %.5f %.5f %.5f", at[0], at[1], at[2])));
            if (u >= 10 && u <= 14) {
                Vec3 d = new Vec3(at[3], at[4], at[5]).subtract(p.getEyePosition());
                float yaw = (float) (Math.atan2(-d.x, d.z) * 180.0D / Math.PI), pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0D / Math.PI);
                p.setYRot(yaw);
                p.setXRot(pitch);
                p.yRotO = yaw;
                p.xRotO = pitch;
            }
            if (u == 13) {
                log.append(String.format(java.util.Locale.ROOT, " [%d: eye %.3f from the hit, %s", i,
                        mc.hitResult == null ? Double.NaN : mc.hitResult.getLocation().distanceTo(p.getEyePosition()), describe(mc)));
                KeyMapping.click(mc.options.keyUse.getDefaultKey());
            }
            if (u == 22) {
                boolean open = p.containerMenu != p.inventoryMenu;
                if (open) opened++;
                log.append(open ? ", opened]" : ", NOT opened]");
                p.closeContainer();
            }
            return false;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            check(opened == SPOTS, name + ": one click opened it from " + opened + " of " + SPOTS + " places;" + log);
        }
    }

    /**
     * Gulliver's pickup (owner, play-test 5): sneak + use with an empty hand on a mob much smaller than the player
     * picks it up. A 1/4 chicken on the world's floor, or standing on 1/2 blocks (lattice content under it).
     */
    private static final class PickUp extends Station {
        final int lane;
        final boolean onLattice;
        String log = "";
        volatile String serverWhy = "";
        boolean hitEntity;

        PickUp(String name, int lane, boolean onLattice) {
            super(name);
            this.lane = lane;
            this.onLattice = onLattice;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            LatticeWorld w = LatticeWorld.of(world);
            floor(w, lane);
            double y = FLOOR + 1;
            if (onLattice) {
                for (int dx = 0; dx < 2; dx++)
                    for (int dz = -1; dz < 1; dz++) w.place(-1, 8 + dx, 2 * (FLOOR + 1), 2 * lane + dz, Blocks.DIRT.defaultBlockState(), true);
                y += 0.5D;
            }
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            command(server, "kill @e[tag=gbpick]");
            command(server, String.format(java.util.Locale.ROOT, "summon chicken 4.5 %.2f %.2f {NoAI:1b,Tags:[\"gbpick\"]}", y, lane + 0.0D));
            command(server, "gulliver size @e[tag=gbpick] 0.25");
            command(server, String.format(java.util.Locale.ROOT, "tp @p 3.0 %d %.2f", FLOOR + 1, lane + 0.0D));
        }

        private net.minecraft.world.entity.animal.chicken.@Nullable Chicken chicken(Minecraft mc) {
            if (mc.level == null) return null;
            AABB box = new AABB(3.0D, FLOOR, lane - 2.0D, 6.0D, FLOOR + 3.0D, lane + 2.0D);
            java.util.List<net.minecraft.world.entity.animal.chicken.Chicken> l = mc.level.getEntitiesOfClass(net.minecraft.world.entity.animal.chicken.Chicken.class, box);
            l.removeIf(e -> !e.isAlive()); // the last station's chicken may still be dying
            return l.isEmpty() ? null : l.get(0);
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            var c = chicken(mc);
            if (t >= 40 && t <= 70 && c != null) {
                Vec3 d = c.getBoundingBox().getCenter().subtract(p.getEyePosition());
                float yaw = (float) (Math.atan2(-d.x, d.z) * 180.0D / Math.PI), pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180.0D / Math.PI);
                p.setYRot(yaw);
                p.setXRot(pitch);
                p.yRotO = yaw;
                p.xRotO = pitch;
            }
            if (t == 40) mc.options.keyShift.setDown(true);
            if (t == 50) {
                hitEntity = mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult eh && eh.getEntity() == c;
                log = String.format(java.util.Locale.ROOT, "chicken %s size %.3f, hit %s", c == null ? "missing" : "there",
                        c == null ? Double.NaN : gulliverblocks.api.Bodies.size(c), describe(mc));
                KeyMapping.click(mc.options.keyUse.getDefaultKey());
                MinecraftServer server = mc.getSingleplayerServer();
                if (server != null && c != null) {
                    java.util.UUID id = c.getUUID();
                    server.execute(() -> {
                        ServerPlayer sp = server.getPlayerList().getPlayers().get(0);
                        net.minecraft.world.entity.Entity sc = ((ServerLevel) sp.level()).getEntity(id);
                        String why;
                        try {
                            Class<?> h = Class.forName("gulliver.common.ShoulderHelper");
                            why = "server: sneaking " + sp.isShiftKeyDown() + ", hand empty " + sp.getMainHandItem().isEmpty()
                                    + ", canCarry " + h.getMethod("canCarry", net.minecraft.world.entity.LivingEntity.class, net.minecraft.world.entity.Entity.class).invoke(null, sp, sc)
                                    + ", sizes " + gulliverblocks.api.Bodies.size(sp) + "/" + (sc == null ? "?" : gulliverblocks.api.Bodies.size(sc) + " width " + sc.getBbWidth());
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            why = "server: " + e;
                        }
                        serverWhy = why;
                    });
                }
            }
            if (t == 70) mc.options.keyShift.setDown(false);
            return t >= 80;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            var c = chicken(mc);
            // Gulliver holds a picked-up mob in its own hand slot (not by riding): the player's hand entity
            Object hand = null;
            try {
                hand = Class.forName("gulliver.access.IGulliverShoulderInternal").getMethod("gulliver$getHandEntity").invoke(sp == null ? p : sp);
            } catch (ReflectiveOperationException | RuntimeException e) {
                log += "; no Gulliver hand slot (" + e + ")";
            }
            // the hand holds this station's chicken (looked up on the server: the client may still list an older one)
            net.minecraft.world.entity.Entity held = sp != null && hand instanceof java.util.UUID u ? ((ServerLevel) sp.level()).getEntity(u) : null;
            boolean carried = held != null && held.entityTags().contains("gbpick") && held.isAlive();
            check(carried, name + ": the chicken is picked up (" + log + ", hand " + hand + "; " + serverWhy + (hitEntity ? "" : "; the crosshair was not on it") + ")");
            if (carried && server(mc) != null) server(mc).execute(() -> command(server(mc), "execute as @p run shoulderentity drop"));
            MinecraftServer server = mc.getSingleplayerServer();
            if (server != null) server.execute(() -> command(server, "kill @e[tag=gbpick]"));
        }

        private static @Nullable MinecraftServer server(Minecraft mc) {
            return mc.getSingleplayerServer();
        }
    }

    /**
     * Paper glides only while it is well bigger than its holder and the holder can hold it (D301, D310-D312; owner,
     * play-tests 4 and 6): a 1/8 player falling with a normal or 1/2 sheet glides, with a 1/8 or 1/4 sheet it
     * doesn't, nor with a 2x sheet, which is too big to hold (creative keeps it in the hand, D317).
     */
    private static final class Paper extends Station {
        final int lane, k;
        final boolean wantGlide;
        boolean creative;
        boolean glided;
        double fell;
        int airborne;
        String where = "";

        Paper(String name, int lane, int k, boolean wantGlide) {
            super(name);
            this.lane = lane;
            this.k = k;
            this.wantGlide = wantGlide;
        }

        Paper inCreative() {
            creative = true;
            return this;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), lane);
            command(server, creative ? "gamemode creative @p" : "gamemode survival @p");
            command(server, "clear @p");
            command(server, "item replace entity @p weapon.mainhand with minecraft:paper" + (k == 0 ? "" : "[lilliput_unbound:scale=" + k + "]"));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            // the drop starts now (a teleport in setup came long before tick 0: a body without a glider had landed)
            MinecraftServer server = mc.getSingleplayerServer();
            if (t == 0 && server != null)
                server.execute(() -> command(server, String.format(java.util.Locale.ROOT, "tp @p 4.5 %d %.1f", FLOOR + 30, lane + 0.5D)));
            if (t == 5) fell = p.getY();
            if (t == 10) where = String.format(java.util.Locale.ROOT, "at y %.2f", p.getY());
            if (t >= 10 && t <= 25 && !p.onGround()) airborne++;
            if (t >= 10 && t <= 25) {
                try {
                    Object g = Class.forName("gulliver.api.IResizeableLiving").getMethod("isGliding").invoke(p);
                    if (Boolean.TRUE.equals(g)) glided = true;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // not Gulliver: never glides
                }
            }
            if (t == 25) fell -= p.getY();
            return t >= 40;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            // in the air the whole time (a glide test on the ground proves nothing)
            check(glided == wantGlide && airborne == 16, name + ": " + (glided ? "glided" : "did not glide") + " " + where + ", airborne " + airborne + "/16 ticks, fell " + String.format(java.util.Locale.ROOT, "%.2f", fell)
                    + " blocks in 20 ticks, holding " + p.getMainHandItem().getItem() + " scale " + gulliverblocks.api.ItemScale.of(p.getMainHandItem()));
        }
    }

    /** A server command, then a wait (e.g. Gulliver resizing the player). */
    private static final class Command extends Station {
        final String command;
        final int wait;

        Command(String name, String command, int wait) {
            super(name);
            this.command = command;
            this.wait = wait;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            LatticePlayerScenario.command(server, command);
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            return t >= wait;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            GulliverBlocks.LOGGER.info("playtest {}: body size now {}", name, gulliverblocks.api.Bodies.size(p));
        }
    }

    /** A stone floor (world blocks) at y FLOOR under lane z0 (z0 - 2 .. z0 + 2), x -2 .. 24. */
    /**
     * Shooting a scaled bow (play-test 7, D405): the player draws a bow of lattice k with arrows of k for 20 ticks
     * and lets go. The client must show the arrow within three ticks (the shot's round trip, as vanilla's) at its size, keep it in front of the player for
     * its first eight ticks (the owner's 1/8 arrow wasn't seen) and fly it on the server's path: the client's height
     * at each distance is compared with the server's flight, sampled on the server thread.
     */
    private static final class Shot extends Station {
        static final int DRAW_FROM = 5, FOLLOW = 16;
        final int z0, k;
        /** bow (drawn 20 ticks), crossbow (charged 30 ticks, fired by a second click), trident (held 15 ticks). */
        final String weapon;
        final int release;
        int released = -1, seenAt = -1, arrowId = -1, inView, followed;
        float scaleSeen = Float.NaN;
        double ox, oz, maxAngle;
        final List<double[]> client = new ArrayList<>();
        final java.util.concurrent.ConcurrentLinkedQueue<double[]> server = new java.util.concurrent.ConcurrentLinkedQueue<>();
        final StringBuilder trace = new StringBuilder();

        Shot(String name, int z0, int k, String weapon) {
            super(name);
            this.z0 = z0;
            this.k = k;
            this.weapon = weapon;
            this.release = DRAW_FROM + (weapon.equals("crossbow") ? 30 : weapon.equals("trident") ? 15 : 20);
        }

        /** The tick the projectile leaves: the release, or for a crossbow the second click after charging. */
        int shot() {
            return weapon.equals("crossbow") ? release + 4 : release;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), z0);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            command(server, "kill @e[type=arrow]");
            String scale = k == 0 ? "" : "[lilliput_unbound:scale=" + k + "]";
            command(server, "item replace entity @p weapon.mainhand with minecraft:" + weapon + scale);
            if (!weapon.equals("trident")) command(server, "give @p minecraft:arrow" + scale + " 16");
            command(server, String.format(java.util.Locale.ROOT, "tp @p 2.5 %d %.1f -90 -5", FLOOR + 1, z0 + 0.5D));
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            p.setYRot(-90.0F);
            p.setXRot(-5.0F);
            int fire = shot();
            mc.options.keyUse.setDown((t >= DRAW_FROM && t < release) || (fire != release && t >= fire && t < fire + 2));
            if (t == fire) {
                released = t;
                ox = p.getX();
                oz = p.getZ();
            }
            if (released < 0) return false;
            net.minecraft.world.entity.Entity arrow = arrowId < 0 ? null : mc.level.getEntity(arrowId);
            if (arrowId < 0) {
                for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
                    if (e instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow && e.distanceTo(p) < 24.0D) {
                        arrow = e;
                        arrowId = e.getId();
                        seenAt = t - released;
                        scaleSeen = ClientProjectiles.renderScale(e);
                        break;
                    }
                }
            }
            if (arrow != null) {
                followed++;
                Vec3 eye = p.getEyePosition(), to = arrow.position().subtract(eye);
                double angle = Math.toDegrees(Math.acos(Math.max(-1.0D, Math.min(1.0D, to.normalize().dot(p.getLookAngle())))));
                if (followed <= 8) {
                    maxAngle = Math.max(maxAngle, angle);
                    if (angle < 30.0D) inView++;
                }
                client.add(new double[]{Math.hypot(arrow.getX() - ox, arrow.getZ() - oz), arrow.getY()});
                if (followed <= 4 || followed % 4 == 0)
                    trace.append(String.format(java.util.Locale.ROOT, " c%d(%.3f,%.3f,%.3f v%.3f)", followed, arrow.getX(), arrow.getY(), arrow.getZ(), arrow.getDeltaMovement().y));
                MinecraftServer srv = mc.getSingleplayerServer();
                int id = arrowId;
                if (srv != null) srv.execute(() -> {
                    net.minecraft.world.entity.Entity sa = srv.overworld().getEntity(id);
                    if (sa != null) server.add(new double[]{Math.hypot(sa.getX() - ox, sa.getZ() - oz), sa.getY()});
                });
            }
            return t - released > 40 || followed >= FOLLOW;
        }

        /** The server's height at a distance, between its two samples around it; NaN outside its flight. */
        private double serverY(List<double[]> path, double h) {
            for (int i = 1; i < path.size(); i++) {
                double[] a = path.get(i - 1), b = path.get(i);
                if (h >= a[0] && h <= b[0] && b[0] > a[0]) return a[1] + (b[1] - a[1]) * (h - a[0]) / (b[0] - a[0]);
            }
            return Double.NaN;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            mc.options.keyUse.setDown(false);
            List<double[]> path = new ArrayList<>(server);
            path.sort(java.util.Comparator.comparingDouble(a -> a[0]));
            double maxDy = 0.0D;
            int compared = 0;
            String worst = "";
            for (int i = 0; i < client.size(); i++) {
                double[] c = client.get(i);
                double y = serverY(path, c[0]);
                if (Double.isNaN(y)) continue;
                compared++;
                if (Math.abs(c[1] - y) > maxDy) {
                    maxDy = Math.abs(c[1] - y);
                    worst = String.format(java.util.Locale.ROOT, " worst at client sample %d (h %.3f: client %.4f, server %.4f)", i + 1, c[0], c[1], y);
                }
            }
            StringBuilder sv = new StringBuilder(" server");
            for (int i = 0; i < Math.min(6, path.size()); i++) sv.append(String.format(java.util.Locale.ROOT, " (%.3f,%.4f)", path.get(i)[0], path.get(i)[1]));
            trace.append(worst).append(sv);
            double size = Math.scalb(1.0D, k);
            String detail = String.format(java.util.Locale.ROOT,
                    "seen %d ticks after the release at scale %.4f, in view %d/8 (widest %.1f deg), client-server height %.4f (%.2f own blocks) over %d points (server %d samples, flew %.2f)%s",
                    seenAt, scaleSeen, inView, maxAngle, maxDy, maxDy / size, compared, path.size(), path.isEmpty() ? 0.0D : path.get(path.size() - 1)[0], trace);
            MinecraftServer server = mc.getSingleplayerServer();
            if (server != null) server.execute(() -> command(server, "kill @e[type=arrow]"));
            // in the arrow's own blocks: a position packet can cost the client one tick of travel but not of falling, which
            // vanilla shows at its scale too (about 0.8 blocks over 16 ticks, the "size 1: shoot a normal bow" reference);
            // world gravity on a 1/8 arrow was some 45 own blocks off
            boolean ok = seenAt >= 0 && seenAt <= 3 && Math.abs(scaleSeen - size) < 1.0E-4D && inView == 8 && compared >= 6 && maxDy / size < 1.0D;
            check(ok, name + ": " + detail);
        }
    }

    /**
     * Arrows of different sizes stuck in the player (play-test 7, D406): the server shoots arrows of the given lattices
     * at the player one after another; each must stick, and the client must draw the i-th at the given size next to
     * the body (1/8 in a normal body: 1/8; normal in a 1/8 body: Gulliver's cap of 2, #35).
     */
    private static final class Stuck extends Station {
        /** The attribute's id; "generic." before 1.21.2, where the command failed unseen and the first arrow threw the body away. */
        //#if MC >= 1.21.2
        static final String KNOCKBACK_RESISTANCE = "knockback_resistance";
        //#else
        //$$ static final String KNOCKBACK_RESISTANCE = "generic.knockback_resistance";
        //#endif
        final int z0;
        final int[] lattices;
        final float[] want;
        int next, firedAt = -100, count;
        volatile int lastArrow = -1;
        final StringBuilder seen = new StringBuilder(), flight = new StringBuilder();

        Stuck(String name, int z0, int[] lattices, float[] want) {
            super(name);
            this.z0 = z0;
            this.lattices = lattices;
            this.want = want;
        }

        @Override
        void setup(MinecraftServer server, ServerLevel world) {
            floor(LatticeWorld.of(world), z0);
            command(server, "gamemode survival @p");
            command(server, "clear @p");
            command(server, "effect give @p minecraft:regeneration 30 4 true");
            command(server, "effect give @p minecraft:absorption 30 4 true");
            // the arrows' knockback is its own station's matter: here the body stays where the arrows are aimed
            command(server, "attribute @p minecraft:" + KNOCKBACK_RESISTANCE + " base set 1");
            command(server, String.format(java.util.Locale.ROOT, "tp @p 2.5 %d %.1f -90 0", FLOOR + 1, z0 + 0.5D));
            ServerPlayer sp = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
            if (sp != null) sp.setArrowCount(0);
        }

        private void fire(MinecraftServer server, int k) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                if (sp == null) return;
                ServerLevel w = (ServerLevel) sp.level();
                net.minecraft.world.entity.projectile.arrow.Arrow a = net.minecraft.world.entity.EntityTypes.ARROW.create(w, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (a == null) return;
                double s = Math.scalb(1.0D, k);
                // 1.45 away, not 1.5: vanilla 1.21.10 widens its targets by 0.05 a tick in an arrow's first ticks, and an arrow that
                // ends a tick between the two edges starts the next one inside and flies through (from 1.5 a 1/8 arrow did)
                a.snapTo(sp.getX() + 1.45D, sp.getY() + sp.getBbHeight() * 0.5D, sp.getZ(), 90.0F, 0.0F);
                a.setDeltaMovement(-0.6D * Math.max(s, 0.5D), 0.0D, 0.0D);
                a.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
                a.setNoGravity(true); // straight at the body: a normal arrow dropped under a 1/8 player's 0.2-block height
                if (k != 0) a.addTag(gulliverblocks.matter.Exporter.HOME + k);
                w.addFreshEntity(a);
                lastArrow = a.getId();
                seen.append(String.format(java.util.Locale.ROOT, " fired %d from (%.3f,%.3f,%.3f) at body (%.3f,%.3f,%.3f) %.3fx%.3f;", k, a.getX(), a.getY(), a.getZ(),
                        sp.getX(), sp.getY(), sp.getZ(), sp.getBbWidth(), sp.getBbHeight()));
            });
        }

        @Override
        boolean drive(Minecraft mc, LocalPlayer p, int t) {
            MinecraftServer server = mc.getSingleplayerServer();
            if (server == null) return true;
            count = p.getArrowCount();
            if (p.isDeadOrDying()) seen.append(" died at ").append(t).append(";");
            if (firedAt >= 0 && t - firedAt == 12) {
                int id = lastArrow;
                server.execute(() -> {
                    net.minecraft.world.entity.Entity a = id < 0 ? null : server.overworld().getEntity(id);
                    seen.append(a == null ? " arrow gone;" : String.format(java.util.Locale.ROOT, " arrow at (%.3f,%.3f,%.3f) v %s ground %s;",
                            a.getX(), a.getY(), a.getZ(), a.getDeltaMovement(), a.getDeltaMovement().lengthSqr() < 1.0E-8D));
                });
            }
            // what the server has of the arrow and the body while it flies past: a missed arrow's diagnosis
            if (firedAt >= 0 && t - firedAt >= 2 && t - firedAt <= 8) {
                int id = lastArrow;
                server.execute(() -> {
                    ServerPlayer sp = player(server);
                    net.minecraft.world.entity.Entity a = id < 0 ? null : server.overworld().getEntity(id);
                    if (a != null && sp != null) flight.append(String.format(java.util.Locale.ROOT, " [%.3f box %.2f..%.2f y %.2f..%.2f %s%s%s%s]", a.getX(),
                            sp.getBoundingBox().minX, sp.getBoundingBox().maxX, sp.getBoundingBox().minY, sp.getBoundingBox().maxY,
                            sp.canBeHitByProjectile() ? "hittable" : "NOT HITTABLE", sp.isPassenger() ? " riding" : "", sp.isSpectator() ? " spectator" : "",
                            sp.isVehicle() ? " carrying " + sp.getPassengers() : ""));
                });
            }
            // past the body's hurt invulnerability (10 ticks): an arrow that hits then bounces off instead of sticking
            if (next < lattices.length && count == next && t - firedAt > 25) {
                fire(server, lattices[next]);
                firedAt = t;
                next++;
            }
            return (count >= lattices.length && t - firedAt > 6) || t > 160;
        }

        @Override
        void judge(Minecraft mc, LocalPlayer p, @Nullable ServerPlayer sp) {
            boolean ok = p.getArrowCount() >= lattices.length;
            for (int i = 0; i < lattices.length; i++) {
                float got = ClientProjectiles.stuckProportion(p.getId(), i);
                seen.append(String.format(java.util.Locale.ROOT, " arrow %d (lattice %d): %.4f next to the body (want %.4f), model factor %.4f;",
                        i, lattices[i], got, want[i], ClientProjectiles.stuckFactor(p.getId(), i)));
                ok &= Math.abs(got - want[i]) < 1.0E-3F;
            }
            check(ok, name + ": " + p.getArrowCount() + " stuck;" + seen + (ok ? "" : " flight:" + flight));
            MinecraftServer server = mc.getSingleplayerServer();
            if (server != null) server.execute(() -> {
                command(server, "attribute @p minecraft:" + KNOCKBACK_RESISTANCE + " base set 0");
                ServerPlayer s = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
                if (s != null) s.setArrowCount(0);
            });
        }
    }

    private static void floor(LatticeWorld w, int z0) {
        for (int x = -2; x <= 24; x++)
            for (int z = z0 - 2; z <= z0 + 2; z++) w.place(0, x, FLOOR, z, Blocks.STONE.defaultBlockState(), true);
    }

    private static void fill(LatticeWorld w, int k, int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) {
                    String err = w.place(k, x, y, z, s, true);
                    if (err != null) GulliverBlocks.LOGGER.info("playtest place {} at {},{},{},{}: {}", s, k, x, y, z, err);
                }
    }

    // ------------------------------------------------------------------ the run

    /** Called every client tick (ClientLattices.tick); does nothing unless enabled. */
    public static void tick() {
        if (!ENABLED || finished) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return;
        ticks++;
        // A screen pauses singleplayer: close any (Gulliver offers a starter size on the first join), except a
        // container screen a station opened itself (its menu doesn't pause).
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>))
            mc.gui.setScreen(null);
        if (ticks == 40) {
            boolean gulliver = server.getCommands().getDispatcher().getRoot().getChild("basesize") != null;
            stations(gulliver);
            server.execute(() -> {
                for (String c : new String[]{"time set noon", "time pause", "weather clear", "gamerule doMobSpawning false",
                        "gamerule doDaylightCycle false", "difficulty peaceful", "gamemode survival @p"}) command(server, c);
            });
            GulliverBlocks.LOGGER.info("playtest: {} stations{}", STATIONS.size(), gulliver ? " (Gulliver present)" : "");
        }
        if (ticks < 80) return;
        LocalPlayer p = mc.player;
        if (station < 0 || station >= STATIONS.size()) {
            if (station < 0) next(server);
            else finish(mc);
            return;
        }
        Station s = STATIONS.get(station);
        RECENT.addFirst(p.position());
        while (RECENT.size() > 4) RECENT.removeLast();
        int t = stationTicks++;
        if (t == SETTLE - 1) {
            corrections = 0;
            vehicleCorrections = 0;
        }
        if (t < SETTLE) return;
        if (driveDone < 0) {
            if (s.drive(mc, p, t - SETTLE)) driveDone = t;
            return;
        }
        if (t < driveDone + AFTER) {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
            return;
        }
        ServerPlayer sp = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().get(0);
        try {
            s.judge(mc, p, sp);
        } catch (RuntimeException e) {
            check(false, s.name + ": judging failed: " + e);
        }
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> keep(mc, s.name, image));
        next(server);
    }

    private static int driveDone = -1;

    /** The local player's positions of the last ticks, newest first (the server applies each a tick or so later). */
    private static final java.util.ArrayDeque<Vec3> RECENT = new java.util.ArrayDeque<>();

    /**
     * How far the server's position is from the client's: the distance to the
     * nearest of the client's last positions, since the server applies each
     * move packet up to a couple of ticks after the client made the move.
     */
    private static double lag(Vec3 server) {
        double best = Double.POSITIVE_INFINITY;
        for (Vec3 v : RECENT) best = Math.min(best, v.distanceTo(server));
        return best;
    }

    private static void next(MinecraftServer server) {
        station++;
        stationTicks = 0;
        driveDone = -1;
        if (station >= STATIONS.size()) return;
        Station s = STATIONS.get(station);
        GulliverBlocks.LOGGER.info("playtest station {}: {}", station, s.name);
        if (s instanceof Walk w && w.baseline) {
            gulliverblocks.seam.Seams.client = null;
        } else if (gulliverblocks.seam.Seams.client == null) {
            ClientSeams.init();
            ClientSeams.changed();
            check(baselineCorrections > 0, "the scenario sees play-test 1's bug: " + baselineCorrections + " corrections in "
                    + baselines + " stations without the client's marker shapes");
        }
        server.execute(() -> {
            try {
                s.setup(server, server.overworld());
            } catch (RuntimeException e) {
                GulliverBlocks.LOGGER.error("playtest station {} setup failed", s.name, e);
            }
        });
    }

    private static void keep(Minecraft mc, String name, com.mojang.blaze3d.platform.NativeImage image) {
        try (image) {
            java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
            dir.mkdirs();
            image.writeToFile(new java.io.File(dir, "playtest_" + name.replaceAll("[^a-z0-9]+", "_") + ".png"));
        } catch (java.io.IOException e) {
            GulliverBlocks.LOGGER.warn("playtest screenshot {} failed: {}", name, e.toString());
        }
    }

    private static void check(boolean ok, String what) {
        CHECKS.add(new String[]{ok ? "ok" : "FAIL", what});
        GulliverBlocks.LOGGER.info("playtest check {} {}", ok ? "ok" : "FAIL", what);
    }

    private static void finish(Minecraft mc) {
        finished = true;
        int failed = 0;
        for (String[] c : CHECKS) if (!c[0].equals("ok")) failed++;
        GulliverBlocks.LOGGER.info("{} {} ({} checks, {} failed)", TAG, failed == 0 && !CHECKS.isEmpty() ? "PASS" : "FAIL", CHECKS.size(), failed);
        mc.stop();
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
