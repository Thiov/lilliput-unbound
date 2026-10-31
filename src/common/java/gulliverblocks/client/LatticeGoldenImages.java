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
    /** World origin of scene k: one scene per 512 blocks along x, at y 200. */
    static final int BASE_X = 100_000, BASE_Y = 200, BASE_Z = 100_000;
    private static int ticks;
    private static int shot = -1;
    private static final Map<Integer, int[]> IMAGES = new HashMap<>();
    private static int width, height;
    private static final List<String> RESULTS = new ArrayList<>();

    private LatticeGoldenImages() {}

    /** World origin of the scene at lattice k. */
    static double[] origin(int index) {
        return new double[]{BASE_X + 512.0D * index, BASE_Y, BASE_Z};
    }

    /** Scene cells (x, y, z) and what stands there, in lattice-k cells from the scene origin. */
    static List<Object[]> scene() {
        List<Object[]> out = new ArrayList<>();
        for (int x = 0; x < 4; x++)
            for (int z = 0; z < 4; z++) out.add(new Object[]{x, 0, z, x == 3 && z == 3 ? Blocks.WATER.defaultBlockState()
                    : (x + z) % 3 == 0 ? Blocks.DIRT.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState()});
        out.add(new Object[]{1, 1, 1, Blocks.TORCH.defaultBlockState()});
        out.add(new Object[]{2, 1, 1, Blocks.GLASS.defaultBlockState()});
        out.add(new Object[]{1, 1, 2, Blocks.CHEST.defaultBlockState()});
        out.add(new Object[]{2, 1, 2, Blocks.OAK_LEAVES.defaultBlockState()});
        out.add(new Object[]{2, 2, 2, Blocks.OAK_LEAVES.defaultBlockState()});
        return out;
    }

    /** Called every client tick (ClientLattices.tick); does nothing unless enabled. */
    public static void tick() {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return;
        ticks++;
        if (ticks == 40) server.execute(() -> build(server));
        // Per scene: teleport at 100 + 60 i, screenshot at 100 + 60 i + 50 (meshes compiled, light settled).
        int i = (ticks - 100) / 60, phase = (ticks - 100) % 60;
        if (ticks >= 100 && i < LATTICES.length) {
            if (phase == 0) {
                // The HUD (spectator: crosshair only) is the same in every shot, so it cancels out of the comparison.
                int idx = i;
                server.execute(() -> placeCamera(server, idx));
            } else if (phase == 50 && shot != i) {
                shot = i;
                int k = LATTICES[i];
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> keep(mc, k, image));
            }
        } else if (ticks == 100 + 60 * LATTICES.length + 20) {
            finish(mc);
        }
    }

    private static void build(MinecraftServer server) {
        ServerLevel world = server.overworld();
        LatticeWorld w = LatticeWorld.of(world);
        for (int i = 0; i < LATTICES.length; i++) {
            int k = LATTICES[i];
            double[] o = origin(i);
            for (Object[] c : scene()) {
                int x = (int) c[0], y = (int) c[1], z = (int) c[2];
                BlockState s = (BlockState) c[3];
                if (k == 0) {
                    world.setBlockAndUpdate(new net.minecraft.core.BlockPos((int) o[0] + x, (int) o[1] + y, (int) o[2] + z), s);
                } else {
                    int ox = (int) Math.floor(Math.scalb(o[0], -k)), oy = (int) Math.floor(Math.scalb(o[1], -k)), oz = (int) Math.floor(Math.scalb(o[2], -k));
                    String err = w.place(k, ox + x, oy + y, oz + z, s, true);
                    if (err != null) RESULTS.add("lattice " + k + " cell " + x + "," + y + "," + z + ": " + err);
                }
            }
        }
    }

    /** The camera 6 cells from the scene's corner, looking at its centre; scaled by 2^k with the scene. */
    private static void placeCamera(MinecraftServer server, int index) {
        ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
        if (p == null) return;
        int k = LATTICES[index];
        double s = Math.scalb(1.0D, k);
        double[] o = origin(index);
        double ox = k == 0 ? o[0] : Math.floor(Math.scalb(o[0], -k)) * s;
        double oy = k == 0 ? o[1] : Math.floor(Math.scalb(o[1], -k)) * s;
        double oz = k == 0 ? o[2] : Math.floor(Math.scalb(o[2], -k)) * s;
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
        }
        for (String r : RESULTS) GulliverBlocks.LOGGER.info("golden {}", r);
        GulliverBlocks.LOGGER.info("GULLIVER BLOCKS GOLDEN IMAGES {}", ok ? "PASS" : "FAIL");
        mc.stop();
    }
}
