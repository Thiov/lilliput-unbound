package gulliverblocks.client;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * The client check of frame prediction (R5 frames; scripts/framecheck.sh,
 * docs/status/R5-frames.md). Enabled only with
 * {@code -Dlilliput_unbound.framecheck=true} (gradle {@code -Pframecheck}),
 * in the singleplayer world "framecheck", with Gulliver on the classpath.
 *
 * A real local player, resized through Gulliver, is driven by key presses
 * through a few scenes built for its size: jumping onto a block of its own
 * lattice, stepping over finer blocks and walking into a coarser wall,
 * swimming in water of its own lattice and in world water, climbing a
 * ladder of its own lattice. Every tick the client's position is compared
 * with the integrated server's player (sampled on the server thread), and
 * the position corrections the server sends are counted. One line per
 * scene, then "LILLIPUT UNBOUND FRAME CHECK PASS|FAIL", then the game quits.
 *
 * A scene: {@link #build} (server thread) and {@link #keys}; the driver
 * around them is generic, so scenes can move into another harness as they
 * are.
 */
public final class FramePredictionCheck {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.framecheck");
    private static final String[] SCENES = {"jump", "bumps", "swim", "ocean", "ladder"};
    private static final int FLOOR_Y = 104, RUN_TICKS = 90, COOL_TICKS = 12;

    private enum Stage {BOOT, PREPARE, SETTLE, RUN, COOL, DONE}

    private static Stage stage = Stage.BOOT;
    private static int ticks, sizeIndex, sceneIndex;
    private static double[] sizes;
    private static boolean failed;
    private static final List<String> LINES = new ArrayList<>();

    // one run
    private static volatile int corrections;
    private static final ConcurrentLinkedDeque<Vec3> RECENT = new ConcurrentLinkedDeque<>();
    private static volatile double maxDiff;
    private static volatile int serverLattice, samples;
    private static volatile boolean built;
    private static int differences;
    private static int tickCount0;
    private static volatile String buildError;
    private static Vec3 start = Vec3.ZERO;
    private static double maxY;
    private static int waterTicks, clientLattice, framedTicks;

    private FramePredictionCheck() {}

    /** Client thread: the server sent a position (a correction, or the answer to a teleport). */
    public static void onCorrection() {
        corrections++;
    }

    private static double[] sizes() {
        String s = System.getProperty("lilliput_unbound.framecheck.sizes", "0.125,0.5,1,2,8");
        String[] parts = s.split(",");
        double[] out = new double[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = Double.parseDouble(parts[i].trim());
        return out;
    }

    private static int latticeOf(double size) {
        return (int) Math.round(Math.log(size) / Math.log(2.0D));
    }

    /** World origin of a scene: multiples of 8 blocks, so every lattice's cells line up there. */
    private static int[] origin() {
        int k = latticeOf(sizes[sizeIndex]);
        int span = Math.max(48, (int) Math.scalb(28.0D, k) + 32) & ~7;
        return new int[]{sceneIndex * span, FLOOR_Y, sizeIndex * 256};
    }

    static void tick() {
        if (!ENABLED || stage == Stage.DONE) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (p == null || mc.level == null || server == null) return;
        ServerPlayer sp = server.getPlayerList().getPlayer(p.getUUID());
        if (sp == null) return;
        ticks++;
        Options o = mc.options;
        switch (stage) {
            case BOOT -> {
                if (ticks < 60 || !ClientFrames.ready() && ticks < 200) return;
                sizes = sizes();
                GulliverBlocks.LOGGER.info("framecheck start: prediction {}, Gulliver frames {}", ClientFrames.ready() ? "on" : "OFF",
                        gulliverblocks.frame.GulliverFrames.installed() ? "installed" : "MISSING");
                server.execute(() -> {
                    sp.setGameMode(GameType.SURVIVAL);
                    server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                });
                next(Stage.PREPARE);
            }
            case PREPARE -> {
                while (sizeIndex < sizes.length && skip()) advance();
                if (sizeIndex >= sizes.length) {
                    finish(mc);
                    return;
                }
                keys(o, false, false);
                double size = sizes[sizeIndex];
                int k = latticeOf(size);
                int[] at = origin();
                String scene = SCENES[sceneIndex];
                start = startOf(scene, k, at);
                built = false;
                buildError = null;
                Vec3 to = start;
                server.execute(() -> {
                    try {
                        resize(sp, (float) size);
                        build(sp.level(), scene, k, at);
                    } catch (RuntimeException | ReflectiveOperationException | LinkageError e) {
                        buildError = e.toString();
                        GulliverBlocks.LOGGER.error("framecheck build failed", e);
                    }
                    built = true;
                });
                next(Stage.SETTLE);
            }
            case SETTLE -> {
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                p.setYRot(-90.0F);
                p.setXRot(0.0F);
                double size = sizes[sizeIndex];
                boolean sized = Math.abs(Bodies.size(p) - size) < 1.0E-6D && Math.abs(Bodies.size(sp) - size) < 1.0E-6D;
                boolean still = p.getDeltaMovement().horizontalDistanceSqr() < 1.0E-10D;
                // the scene is built and has reached the client before the player is put into it
                if (ticks == 30) {
                    Vec3 to = start;
                    server.execute(() -> sp.connection.teleport(to.x, to.y + 0.01D, to.z, -90.0F, 0.0F));
                }
                // positions still on their way to the server when the run starts count as the client's too
                RECENT.add(p.position());
                while (RECENT.size() > 60) RECENT.poll();
                if (ticks < 300 && (!built || ticks < 80 || !sized || !still)) return;
                if (!sized || buildError != null) {
                    report("NOT RUN (" + (buildError != null ? buildError : "size never arrived: client " + Bodies.size(p) + ", server " + Bodies.size(sp)) + ")", false);
                    advance();
                    next(Stage.PREPARE);
                    return;
                }
                corrections = 0;
                differences = 0;
                maxDiff = 0.0D;
                samples = 0;
                maxY = p.getY();
                waterTicks = framedTicks = 0;
                tickCount0 = p.tickCount;
                start = p.position();
                next(Stage.RUN);
            }
            case RUN, COOL -> {
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                p.setYRot(-90.0F);
                p.setXRot(0.0F);
                boolean run = stage == Stage.RUN;
                String scene = SCENES[sceneIndex];
                keys(o, run, run && !scene.equals("bumps") && !scene.equals("ladder"));
                maxY = Math.max(maxY, p.getY());
                if (p.isInWater()) waterTicks++;
                ScaleFrame.State s = ScaleFrame.state(p);
                clientLattice = s == null ? 0 : s.lattice();
                if (clientLattice != 0) framedTicks++;
                RECENT.add(p.position());
                while (RECENT.size() > 60) RECENT.poll();
                server.execute(() -> sample(sp));
                if (run && ticks >= RUN_TICKS) next(Stage.COOL);
                else if (!run && ticks >= COOL_TICKS) {
                    result(p);
                    advance();
                    next(Stage.PREPARE);
                }
            }
            default -> {
            }
        }
    }

    private static void next(Stage s) {
        stage = s;
        ticks = 0;
    }

    private static void advance() {
        if (++sceneIndex >= SCENES.length) {
            sceneIndex = 0;
            sizeIndex++;
        }
    }

    /** World water at size 1 is the swim scene again; GB_FRAMECHECK_SCENES (comma-separated) picks scenes. */
    private static boolean skip() {
        String only = System.getenv("GB_FRAMECHECK_SCENES");
        if (only != null && !only.isBlank() && !java.util.Arrays.asList(only.split(",")).contains(SCENES[sceneIndex])) return true;
        return SCENES[sceneIndex].equals("ocean") && latticeOf(sizes[sizeIndex]) == 0;
    }

    private static void keys(Options o, boolean forward, boolean jump) {
        o.keyUp.setDown(forward);
        o.keyJump.setDown(jump);
        o.keyShift.setDown(false);
        o.keySprint.setDown(false);
    }

    /** Server thread, between ticks: how far the server's player is from the nearest of the client's recent positions. */
    private static void sample(ServerPlayer sp) {
        Vec3 at = sp.position();
        double best = Double.POSITIVE_INFINITY;
        for (Vec3 c : RECENT) best = Math.min(best, c.distanceTo(at));
        if (best == Double.POSITIVE_INFINITY) return;
        if (best > 1.0E-9D && differences++ < 6) {
            Vec3 near = at;
            for (Vec3 c : RECENT) if (c.distanceTo(at) == best) near = c;
            GulliverBlocks.LOGGER.info("framecheck difference: server {} client {} (server - client {}), server velocity {}, in water {}", at, near,
                    at.subtract(near), sp.getDeltaMovement(), sp.isInWater());
        }
        maxDiff = Math.max(maxDiff, best);
        samples++;
        ScaleFrame.State s = ScaleFrame.state(sp);
        serverLattice = s == null ? 0 : s.lattice();
    }

    private static void result(LocalPlayer p) {
        double size = sizes[sizeIndex];
        int k = latticeOf(size);
        double u = Math.scalb(1.0D, k);
        String scene = SCENES[sceneIndex];
        int[] at = origin();
        // in the player's own units, from the scene origin
        double x = (p.getX() - at[0]) / u, top = (maxY - at[1]) / u, moved = (p.getX() - start.x) / u;
        String why = switch (scene) {
            case "jump" -> top >= 0.9D && x > 6.0D ? null : "did not jump onto and over the block";
            case "bumps" -> top >= 0.45D && x > 7.4D && x < 7.8D ? null : "did not step over the bumps and stop at the wall";
            case "swim" -> waterTicks >= 60 && moved > 0.5D ? null : "did not swim";
            case "ocean" -> waterTicks >= 60 ? null : "did not swim";
            case "ladder" -> top >= 2.5D ? null : "did not climb";
            default -> null;
        };
        boolean framesExpected = k != 0 && ClientFrames.ready();
        if (why == null && framesExpected && (clientLattice != k || serverLattice != k)) why = "not framed at " + k;
        boolean ok = corrections == 0 && maxDiff < 1.0E-9D && samples > RUN_TICKS / 2 && why == null;
        report(String.format(java.util.Locale.ROOT,
                "corrections %d, max client/server difference %.3e blocks (%d samples), frame client %d server %d, framed %d ticks, "
                        + "player ticks %d, health %.1f, end x %.3f, top %.3f, in water %d ticks (own units)%s",
                corrections, maxDiff, samples, clientLattice, serverLattice, framedTicks, p.tickCount - tickCount0, p.getHealth(), x, top, waterTicks, why == null ? "" : " -- " + why), ok);
    }

    private static void report(String what, boolean ok) {
        if (!ok) failed = true;
        String line = "framecheck " + (ok ? "ok  " : "FAIL") + " size " + sizes[sizeIndex] + " " + SCENES[sceneIndex] + ": " + what;
        LINES.add(line);
        GulliverBlocks.LOGGER.info(line);
    }

    private static void finish(Minecraft mc) {
        stage = Stage.DONE;
        keys(mc.options, false, false);
        for (String line : LINES) GulliverBlocks.LOGGER.info(line);
        GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND FRAME CHECK {}", failed || LINES.isEmpty() ? "FAIL" : "PASS");
        mc.stop();
    }

    // ------------------------------------------------------------------ scenes (server thread)

    private static void resize(ServerPlayer sp, float size) throws ReflectiveOperationException {
        if (Bodies.external(sp) == size) return;
        Class.forName("gulliver.api.IResizeableLiving").getMethod("setBaseSize", float.class).invoke(sp, size);
    }

    /** Where the player starts, in world coordinates: on the floor before the scene, or above the water. */
    private static Vec3 startOf(String scene, int k, int[] at) {
        double u = Math.scalb(1.0D, k);
        return switch (scene) {
            case "swim" -> new Vec3(at[0] + 5.5D * u, at[1] + 2.3D * u, at[2] + 0.5D * u);
            case "ocean" -> k < 0 ? new Vec3(at[0] + 2.5D, at[1] + 2.0D + 0.3D * u, at[2] + 0.5D)
                    : new Vec3(at[0] + 5.5D * u, at[1] + 2.3D * u, at[2] + 0.5D * u);
            default -> new Vec3(at[0] + 1.5D * u, at[1], at[2] + 0.5D * u);
        };
    }

    private static void build(ServerLevel world, String scene, int k, int[] at) {
        LatticeWorld w = LatticeWorld.of(world);
        double u = Math.scalb(1.0D, k);
        BlockState stone = Blocks.STONE.defaultBlockState(), glass = Blocks.GLASS.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        // the floor: world stone, its top at the scene's y
        int length = Math.max(16, (int) Math.ceil(20.0D * u)), half = Math.max(4, (int) Math.ceil(4.0D * u));
        for (int x = -8; x < length + 8; x++)
            for (int z = -half - 4; z < half + 4; z++) world.setBlock(new BlockPos(at[0] + x, at[1] - 1, at[2] + z), stone, 3);
        switch (scene) {
            case "jump" -> box(w, world, k, at, 4, 0, -1, 5, 1, 2, stone);
            case "bumps" -> {
                if (k - 1 >= w.minLattice()) box(w, world, k - 1, at, 8, 0, -2, 10, 1, 4, stone);
                else box(w, world, k, at, 4, 0, -1, 5, 1, 2, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                if (k + 1 <= w.maxLattice()) box(w, world, k + 1, at, 4, 0, -1, 5, 1, 1, stone);
                else box(w, world, k, at, 8, 0, -1, 9, 2, 2, stone);
            }
            case "swim" -> basin(w, world, k, at, glass, water);
            case "ocean" -> {
                if (k < 0) {
                    box(w, world, 0, at, 1, 0, -2, 7, 3, 3, glass);
                    box(w, world, 0, at, 2, 2, -1, 6, 3, 2, Blocks.AIR.defaultBlockState());
                    box(w, world, 0, at, 2, 0, -1, 6, 2, 2, water);
                } else {
                    int x0 = (int) (4 * u), x1 = (int) (16 * u), z0 = (int) -u, z1 = (int) (2 * u), y1 = (int) (2 * u);
                    box(w, world, 0, at, x0 - 1, 0, z0 - 1, x1 + 1, y1 + (int) u, z1 + 1, glass);
                    box(w, world, 0, at, x0, y1, z0, x1, y1 + (int) u, z1, Blocks.AIR.defaultBlockState());
                    box(w, world, 0, at, x0, 0, z0, x1, y1, z1, water);
                }
            }
            case "ladder" -> {
                box(w, world, k, at, 5, 0, -1, 6, 4, 2, stone);
                box(w, world, k, at, 4, 0, 0, 5, 4, 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
            }
            default -> {
            }
        }
    }

    /** A basin of lattice j standing on the floor: water 12 x 2 x 3 cells, glass around it one cell higher. */
    private static void basin(LatticeWorld w, ServerLevel world, int j, int[] at, BlockState glass, BlockState water) {
        box(w, world, j, at, 3, 0, -2, 17, 3, -1, glass);
        box(w, world, j, at, 3, 0, 2, 17, 3, 3, glass);
        box(w, world, j, at, 3, 0, -1, 4, 3, 2, glass);
        box(w, world, j, at, 16, 0, -1, 17, 3, 2, glass);
        box(w, world, j, at, 4, 0, -1, 16, 2, 2, water);
    }

    /** Fills cells [x0, x1) x [y0, y1) x [z0, z1) of lattice j, counted from the scene origin. */
    private static void box(LatticeWorld w, ServerLevel world, int j, int[] at, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        int ox = shift(at[0], j), oy = shift(at[1], j), oz = shift(at[2], j);
        for (int x = x0; x < x1; x++)
            for (int y = y0; y < y1; y++)
                for (int z = z0; z < z1; z++) {
                    if (j == 0) {
                        world.setBlock(new BlockPos(ox + x, oy + y, oz + z), state, 3);
                        continue;
                    }
                    String err = w.place(j, ox + x, oy + y, oz + z, state, true);
                    if (err != null) throw new IllegalStateException("place " + state + " at lattice " + j + ": " + err);
                }
    }

    /** A world coordinate (a multiple of 8) in cells of lattice j. */
    private static int shift(int world, int j) {
        return j >= 0 ? world >> j : world << -j;
    }
}
