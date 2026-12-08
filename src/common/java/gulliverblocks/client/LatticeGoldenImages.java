package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The golden-image harness of DESIGN.md 21.5 "Client" (P1's exit test, R2).
 * Prepared, NOT run during development (no game windows until the owner's
 * play-test, D37). Enabled only with {@code -Dgulliver_blocks.golden=true}
 * (gradle {@code -Pgolden}, see docs/status/P1.md), in a singleplayer world
 * named "golden".
 *
 * The same reference scene (grass, dirt, glass, a torch, water, a chest,
 * leaves; 4 x 3 x 4 cells) is built at lattice 0 and at lattices -3, -1, 1
 * and 3, high in the air, each photographed from a camera placed and scaled
 * with it (perspective is scale-invariant). Each scaled image is compared
 * with the vanilla one by {@link GoldenCompare}; screenshots land in
 * {@code screenshots/golden_<k>.png}. One PASS/FAIL line, then the game quits.
 */
public final class LatticeGoldenImages {
    public static final boolean ENABLED = Boolean.getBoolean("gulliver_blocks.golden");
    static final int[] LATTICES = {0, -3, -1, 1, 3};
    /**
     * The scene's origin in level cells, the same in every lattice level (D162): block models with random
     * variants (grass, dirt) and everything else seeded by the block position come out the same. On a chunk
     * corner, so the scene's near faces read their light across the chunk border.
     */
    static final int CELL_X = 1600, CELL_Y = 20, CELL_Z = 1600;
    private static int ticks;
    private static int shot = -1;
    private static final Map<Integer, int[]> IMAGES = new HashMap<>();
    private static int width, height;
    private static final List<String> RESULTS = new ArrayList<>();
    /** Client self-checks: {"ok" or "FAIL", what}. */
    private static final List<String[]> CHECKS = new ArrayList<>();
    private static final int[] REFERENCE_LIGHT = new int[6 * 6 * 6 * 2];

    private LatticeGoldenImages() {}

    /**
     * The scene origin of lattice k in absolute lattice cells (world = 2^k x these): level cells plus the
     * level's anchor, which is tile (0, 0)'s for fine lattices and the y offset of the level.
     */
    static int[] origin(net.minecraft.world.level.dimension.DimensionType world, int k) {
        if (k == 0) return new int[]{CELL_X, CELL_Y, CELL_Z};
        gulliverblocks.lattice.LatticeGeometry g = gulliverblocks.lattice.LatticeGeometry.compute(world, k);
        LatticeTransform t = LatticeTransform.of(k, 0, 0, g == null ? 0 : g.yOffset());
        return new int[]{CELL_X + (int) t.ax(), CELL_Y + (int) t.ay(), CELL_Z + (int) t.az()};
    }

    /** Scene cells (x, y, z) and what stands there, in lattice-k cells from the scene origin. */
    static List<Object[]> scene() {
        List<Object[]> out = new ArrayList<>();
        // The scene is static (D162): the water lies in a basin (floor around it, glass below), so nothing
        // flows while the pictures are taken; coarse dirt, because grass spreads onto dirt.
        for (int x = 0; x < 4; x++)
            for (int z = 0; z < 4; z++) out.add(new Object[]{x, 0, z, x == 1 && z == 1 ? Blocks.WATER.defaultBlockState()
                    : (x + z) % 3 == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState()});
        out.add(new Object[]{1, -1, 1, Blocks.GLASS.defaultBlockState()});
        // A lantern, not a torch: a light source without particles (lattice blocks have no animateTick yet).
        out.add(new Object[]{0, 1, 2, Blocks.LANTERN.defaultBlockState()});
        out.add(new Object[]{2, 1, 1, Blocks.GLASS.defaultBlockState()});
        out.add(new Object[]{1, 1, 2, Blocks.CHEST.defaultBlockState()});
        out.add(new Object[]{2, 1, 2, leaves()});
        out.add(new Object[]{2, 2, 2, leaves()});
        return out;
    }

    /**
     * Creates the harness's world when quick play asks for one that does not
     * exist (MixinQuickPlayGolden): superflat, spectator, commands allowed.
     */
    public static boolean createWorld(Minecraft mc, String id) {
        if (id == null || id.isBlank() || mc.getLevelSource().levelExists(id)) return false;
        net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(id, GameType.SPECTATOR,
                net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(id, settings, new net.minecraft.world.level.levelgen.WorldOptions(0L, false, false),
                LatticeGoldenImages::voidWorld, new net.minecraft.client.gui.screens.TitleScreen());
        return true;
    }

    /** Superflat "The Void": no ground, so the background of every picture is the sky alone. */
    private static net.minecraft.world.level.levelgen.WorldDimensions voidWorld(net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings flat = registries
                .lookupOrThrow(net.minecraft.core.registries.Registries.FLAT_LEVEL_GENERATOR_PRESET)
                .getOrThrow(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets.THE_VOID).value().settings();
        // Vanilla nether and end: flat ones would make the world "experimental" (a confirmation screen on every load).
        return net.minecraft.world.level.levelgen.presets.WorldPresets.createNormalWorldDimensions(registries)
                .replaceOverworldGenerator(registries, new net.minecraft.world.level.levelgen.FlatLevelSource(flat));
    }

    /** Persistent leaves: the scene must not decay between the pictures. */
    private static BlockState leaves() {
        return Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
    }

    /**
     * Light check (14.3): the light a lattice scene is meshed with (the render region's composed light)
     * must equal the world's light at the same cell of the lattice-0 scene, in and around the scene.
     */
    private static void checkLight(Minecraft mc, int index) {
        int k = LATTICES[index];
        if (mc.level == null) return;
        if (k == 0) {
            // The reference: the world's light around the lattice-0 scene, read while the camera is there.
            net.minecraft.core.BlockPos.MutableBlockPos r = new net.minecraft.core.BlockPos.MutableBlockPos();
            int n = 0;
            for (int x = -1; x <= 4; x++) for (int y = -2; y <= 3; y++) for (int z = -1; z <= 4; z++) {
                r.set(CELL_X + x, CELL_Y + y, CELL_Z + z);
                for (net.minecraft.world.level.LightLayer layer : net.minecraft.world.level.LightLayer.values()) {
                    REFERENCE_LIGHT[n++] = mc.level.getBrightness(layer, r);
                }
            }
            return;
        }
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (ClientLatticeLevel level : ClientLattices.levels()) {
            if (level.key().lattice() != k || level.key().tileX() != 0 || level.key().tileZ() != 0) continue;
            int ox = CELL_X, oy = CELL_Y, oz = CELL_Z;
            if (!level.getChunkSource().hasChunk(ox >> 4, oz >> 4)) continue;
            int cells = 0, wrong = 0, shaded = 0, n = 0;
            String first = null;
            LatticeRenderRegion region = null;
            net.minecraft.core.SectionPos at = null;
            for (int x = -1; x <= 4; x++) for (int y = -2; y <= 3; y++) for (int z = -1; z <= 4; z++) {
                p.set(ox + x, oy + y, oz + z);
                net.minecraft.core.SectionPos section = net.minecraft.core.SectionPos.of(p);
                if (!section.equals(at)) {
                    at = section;
                    region = LatticeRenderRegion.create(level, section);
                }
                for (net.minecraft.world.level.LightLayer layer : net.minecraft.world.level.LightLayer.values()) {
                    int got = region.getBrightness(layer, p), want = REFERENCE_LIGHT[n++];
                    cells++;
                    if (got != want && k > 0 && layer == net.minecraft.world.level.LightLayer.SKY && got < want) {
                        // Known, by design (D38, D166): sky light is the darker of the lattice's and the world's,
                        // and the world's falls off per world block in the shade of a big block.
                        shaded++;
                    } else if (got != want) {
                        wrong++;
                        if (wrong <= 40) GulliverBlocks.LOGGER.info("golden light lattice {} {} cell {},{},{}: {}, lattice 0 has {}", k, layer, x, y, z, got, want);
                        if (first == null) first = layer + " at cell " + x + "," + y + "," + z + ": " + got + ", lattice 0 has " + want;
                    }
                }
            }
            CHECKS.add(new String[]{wrong == 0 ? "ok" : "FAIL", "light lattice " + k + ": " + (cells - wrong - shaded) + "/" + cells + " light values equal lattice 0's"
                    + (shaded == 0 ? "" : ", " + shaded + " darker sky values in the big blocks' shade (D166)")
                    + (first == null ? "" : " (first: " + first + ")")});
            return;
        }
        CHECKS.add(new String[]{"FAIL", "light lattice " + k + ": no client lattice level at the scene"});
    }

    /** Called every client tick (ClientLattices.tick); does nothing unless enabled. */
    public static void tick() {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return;
        ticks++;
        if (ticks == 40) server.execute(() -> prepare(server));
        // Per scene (PERIOD ticks): the camera goes there, then the scene is built in front of it (chunks
        // loaded, so light settles as in play), then the picture is taken (meshes compiled, light settled).
        int i = (ticks - START) / PERIOD, phase = (ticks - START) % PERIOD;
        if (ticks >= START && i < LATTICES.length) {
            int idx = i;
            if (phase == 0) {
                // No HUD: the vignette fades with the light where the camera has just been.
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                server.execute(() -> placeCamera(server, idx));
            } else if (phase == 30) {
                server.execute(() -> build(server, idx));
            } else if (phase >= SHOT && shot != i && (animationSteps % ANIMATION_CYCLE == 0 || phase == PERIOD - 1)) {
                shot = i;
                int k = LATTICES[i];
                checkLight(mc, i);
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> keep(mc, k, image));
            }
        } else {
            // Then the crosshair (P4's client half): from just above each scaled lantern, looking down.
            int t = ticks - (START + PERIOD * LATTICES.length), j = t / AIM_PERIOD + 1, aimPhase = t % AIM_PERIOD;
            if (j < LATTICES.length) {
                int idx = j;
                if (aimPhase == 0) server.execute(() -> aimCamera(server, idx));
                else if (aimPhase == AIM_PERIOD - 1) checkAim(mc, idx);
            } else if (j == LATTICES.length && aimPhase == 0) {
                finish(mc);
            }
        }
    }

    /**
     * Ticks per scene, and the first tick of a scene at which its picture may be taken: it is taken when the
     * animated textures are at the start of their cycle (water: 32 frames of 2 steps), so every picture shows
     * the same frame.
     */
    private static final int START = 200, PERIOD = 220, SHOT = 110, ANIMATION_CYCLE = 64;
    /** Steps of the animated textures so far (MixinTextureManagerGolden). */
    public static int animationSteps;

    private static final int AIM_PERIOD = 80;
    /** The lantern's cell in the scene, and the top of its shape in its cell. */
    private static final int[] LANTERN = {0, 1, 2};
    private static final double LANTERN_TOP = 9.0D / 16.0D;

    /** The eye straight above the lantern of scene {@code index}, within reach, looking down. */
    private static void aimCamera(MinecraftServer server, int index) {
        ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
        if (p == null) return;
        int k = LATTICES[index];
        double s = Math.scalb(1.0D, k);
        int[] o = origin(server.overworld().dimensionType(), k);
        double above = Math.min(1.5D * s, 3.0D);
        double ex = (o[0] + LANTERN[0] + 0.5D) * s, ey = (o[1] + LANTERN[1] + LANTERN_TOP) * s + above, ez = (o[2] + LANTERN[2] + 0.5D) * s;
        p.teleportTo(server.overworld(), ex, ey - p.getEyeHeight(), ez, Set.of(), 0.0F, 90.0F, true);
    }

    /**
     * Targeting and outline of a lattice block (DESIGN.md 9.1, 14.5): the crosshair must be on the lantern's
     * cell of lattice k, on its top face, and the outline must be the lantern's own shape at its size and
     * place in world units (or the cube of the piece an action would take, where that is not the block).
     */
    private static void checkAim(Minecraft mc, int index) {
        int k = LATTICES[index];
        String name = "targeting lattice " + k + ": ";
        if (mc.level == null) return;
        int[] o = origin(mc.level.dimensionType(), k);
        gulliverblocks.lattice.octree.LatticeOctree.Cell want = new gulliverblocks.lattice.octree.LatticeOctree.Cell(k, o[0] + LANTERN[0], o[1] + LANTERN[1], o[2] + LANTERN[2]);
        if (!(mc.hitResult instanceof gulliverblocks.hands.LatticeBlockHitResult hit)) {
            CHECKS.add(new String[]{"FAIL", name + "the crosshair is on " + (mc.hitResult == null ? "nothing" : mc.hitResult.getClass().getSimpleName()
                    + " " + mc.hitResult.getType()) + ", not on a lattice block"});
            return;
        }
        boolean cellOk = hit.cell().equals(want) && hit.getDirection() == net.minecraft.core.Direction.UP;
        double s = Math.scalb(1.0D, k);
        double topY = (want.y() + LANTERN_TOP) * s;
        boolean pointOk = Math.abs(hit.getLocation().y - topY) < 1.0e-3 * Math.max(1.0D, s);
        CHECKS.add(new String[]{cellOk && pointOk ? "ok" : "FAIL", name + "crosshair on cell " + hit.cell() + " face " + hit.getDirection()
                + " at y " + hit.getLocation().y + " (lantern " + want + ", top at y " + topY + ")"});

        net.minecraft.client.renderer.state.level.LevelRenderState state = new net.minecraft.client.renderer.state.level.LevelRenderState();
        boolean handled = LatticeTargeting.extractOutline(mc.gameRenderer.mainCamera(), state);
        net.minecraft.client.renderer.state.level.BlockOutlineRenderState outline = state.blockOutlineRenderState;
        if (!handled || outline == null) {
            CHECKS.add(new String[]{"FAIL", "outline lattice " + k + ": no outline for the lattice hit"});
            return;
        }
        gulliverblocks.lattice.octree.LatticeOctree.Cell taken = LatticeTargeting.taken(hit);
        boolean whole = taken.equals(hit.cell());
        net.minecraft.world.phys.AABB got = outline.shape().bounds().move(outline.pos());
        net.minecraft.world.phys.AABB expected;
        if (whole) {
            net.minecraft.world.phys.AABB shape = Blocks.LANTERN.defaultBlockState()
                    .getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).bounds();
            expected = new net.minecraft.world.phys.AABB((want.x() + shape.minX) * s, (want.y() + shape.minY) * s, (want.z() + shape.minZ) * s,
                    (want.x() + shape.maxX) * s, (want.y() + shape.maxY) * s, (want.z() + shape.maxZ) * s);
        } else {
            double ts = Math.scalb(1.0D, taken.k());
            expected = new net.minecraft.world.phys.AABB(taken.x() * ts, taken.y() * ts, taken.z() * ts, (taken.x() + 1) * ts, (taken.y() + 1) * ts, (taken.z() + 1) * ts);
        }
        double eps = 1.0e-4 * Math.max(1.0D, s);
        boolean same = Math.abs(got.minX - expected.minX) < eps && Math.abs(got.minY - expected.minY) < eps && Math.abs(got.minZ - expected.minZ) < eps
                && Math.abs(got.maxX - expected.maxX) < eps && Math.abs(got.maxY - expected.maxY) < eps && Math.abs(got.maxZ - expected.maxZ) < eps;
        CHECKS.add(new String[]{same ? "ok" : "FAIL", "outline lattice " + k + ": " + (whole ? "the lantern's shape" : "the piece " + taken)
                + " spans " + got + (same ? "" : ", expected " + expected)});
    }

    private static void prepare(MinecraftServer server) {
        // The same sky in every picture: noon, the clock stopped, no weather.
        for (String command : new String[]{"time set noon", "time pause", "weather clear"}) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        }
    }

    private static void build(MinecraftServer server, int i) {
        ServerLevel world = server.overworld();
        LatticeWorld w = LatticeWorld.of(world);
        int k = LATTICES[i];
        int[] o = origin(world.dimensionType(), k);
        for (Object[] c : scene()) {
            int x = (int) c[0], y = (int) c[1], z = (int) c[2];
            BlockState s = (BlockState) c[3];
            if (k == 0) {
                world.setBlockAndUpdate(new net.minecraft.core.BlockPos(o[0] + x, o[1] + y, o[2] + z), s);
            } else {
                String err = w.place(k, o[0] + x, o[1] + y, o[2] + z, s, true);
                if (err != null) RESULTS.add("lattice " + k + " cell " + x + "," + y + "," + z + ": " + err);
            }
        }
    }

    /** The camera 6 cells from the scene's corner, looking at its centre; scaled by 2^k with the scene. */
    private static void placeCamera(MinecraftServer server, int index) {
        ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
        if (p == null) return;
        int k = LATTICES[index];
        double s = Math.scalb(1.0D, k);
        int[] o = origin(server.overworld().dimensionType(), k);
        double ox = o[0] * s, oy = o[1] * s, oz = o[2] * s;
        p.setGameMode(GameType.SPECTATOR);
        // Eye at (−2.5, 3, −2.5) cells from the corner; the player's feet are eye height below the eye.
        double ex = ox - 2.5D * s, ey = oy + 3.0D * s, ez = oz - 2.5D * s;
        p.teleportTo(server.overworld(), ex, ey - p.getEyeHeight(), ez, Set.of(), -45.0F, 30.0F, true);
    }

    private static void keep(Minecraft mc, int k, NativeImage image) {
        try (image) {
            width = image.getWidth();
            height = image.getHeight();
            int[] px = new int[width * height];
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) px[y * width + x] = image.getPixel(x, y);
            IMAGES.put(k, px);
            File dir = new File(mc.gameDirectory, "screenshots");
            dir.mkdirs();
            image.writeToFile(new File(dir, "golden_" + k + ".png"));
        } catch (Exception e) {
            RESULTS.add("screenshot " + k + ": " + e);
        }
    }

    /** The water surface's inner part in the picture, as fractions of its width and height (x0, y0, x1, y1). */
    private static final double[] POOL = {0.468D, 0.380D, 0.506D, 0.406D};

    private static int[] crop(int[] px, int x0, int y0, int w, int h) {
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) System.arraycopy(px, (y0 + y) * width + x0, out, y * w, w);
        return out;
    }

    private static void finish(Minecraft mc) {
        int[] ref = IMAGES.get(0);
        boolean ok = ref != null && RESULTS.isEmpty();
        for (int k : LATTICES) {
            if (k == 0) continue;
            int[] img = IMAGES.get(k);
            if (ref == null || img == null || img.length != ref.length) {
                RESULTS.add("lattice " + k + ": no image");
                ok = false;
                continue;
            }
            GoldenCompare.Result r = GoldenCompare.compare(ref, img, width, height, GoldenCompare.CHANNEL_TOLERANCE);
            boolean match = r.matches(GoldenCompare.MAX_DIFFERENT_FRACTION);
            ok &= match;
            RESULTS.add(String.format("lattice %d: %s, %.3f%% pixels differ, mean channel error %.2f", k, match ? "matches" : "DIFFERS",
                    100 * r.differentFraction(), r.meanChannelError()));
            // The pool alone, at a tighter tolerance (D164): fluid must not hide in the whole-image threshold.
            int x0 = (int) (POOL[0] * width), y0 = (int) (POOL[1] * height), pw = (int) (POOL[2] * width) - x0, ph = (int) (POOL[3] * height) - y0;
            int[] poolRef = crop(ref, x0, y0, pw, ph), poolImg = crop(img, x0, y0, pw, ph);
            // A uniform shift is distance fog (the 8x scene is 8x as far away); what is left must be the same water.
            double[] shift = GoldenCompare.meanShift(poolRef, poolImg);
            double worst = Math.max(Math.abs(shift[0]), Math.max(Math.abs(shift[1]), Math.abs(shift[2])));
            GoldenCompare.Result pool = GoldenCompare.compareShifted(poolRef, poolImg, pw, ph, GoldenCompare.POOL_CHANNEL_TOLERANCE, shift);
            boolean poolMatch = pool.matches(GoldenCompare.POOL_MAX_DIFFERENT_FRACTION) && worst <= GoldenCompare.POOL_MAX_SHIFT;
            CHECKS.add(new String[]{poolMatch ? "ok" : "FAIL", String.format(
                    "fluid lattice %d: pool region %.3f%% pixels differ, mean channel error %.2f, uniform shift %.1f", k,
                    100 * pool.differentFraction(), pool.meanChannelError(), worst)});
        }
        for (String r : RESULTS) GulliverBlocks.LOGGER.info("golden {}", r);
        for (String[] c : CHECKS) {
            GulliverBlocks.LOGGER.info("client check {}: {}", c[0], c[1]);
            ok &= c[0].equals("ok");
        }
        GulliverBlocks.LOGGER.info("GULLIVER BLOCKS GOLDEN IMAGES {}", ok ? "PASS" : "FAIL");
        mc.stop();
    }
}
