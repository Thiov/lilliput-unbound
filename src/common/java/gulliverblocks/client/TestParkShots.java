package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GulliverBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A look at the owner's test park (debug/TestPark, round 9): with {@code -Dlilliput_unbound.testpark.shots=true} the
 * client opens the park world, flies to a few viewpoints as a spectator, saves {@code screenshots/testpark_<i>.png}
 * and quits. Runs on a copy of the world; the copy for the owner is never opened.
 */
public final class TestParkShots {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.testpark.shots");
    private static int ticks = -1, shot;
    private static double sx, sy, sz;
    /** Viewpoints relative to the park's corner (spawn x - 6, floor = spawn y - 1, spawn z + 3): x, y, z, yaw, pitch. */
    private static final double[][] VIEWS = {
            {30, 34, -14, 0, 50}, {14, 9, -7, 0, 35}, {38, 9, -7, 0, 35}, {18, 4, -1, 0, 25}, {30, 12, 6, 0, 45}, {6, 9, 17, 0, 50}};

    private TestParkShots() {}

    public static void tick() {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || server == null) return;
        if (mc.gui.screen() != null) mc.gui.setScreen(null);
        ticks++;
        if (ticks == 0) {
            sx = mc.player.getX() - 6;
            sy = mc.player.getY() - 1;
            sz = mc.player.getZ() + 3;
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            server.execute(() -> run(server, "gamemode spectator @a"));
        }
        int view = (ticks - 40) / 60, phase = (ticks - 40) % 60;
        if (ticks < 40 || view > VIEWS.length) return;
        if (view == VIEWS.length) {
            GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND TESTPARK SHOTS DONE ({})", shot);
            mc.stop();
            return;
        }
        double[] v = VIEWS[view];
        if (phase == 0) server.execute(() -> run(server, String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f",
                sx + v[0], sy + v[1], sz + v[2], v[3], v[4])));
        if (phase == 50) {
            int i = view;
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> save(image, i));
        }
    }

    private static void run(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    private static void save(NativeImage image, int i) {
        try (image) {
            Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            image.writeToFile(dir.resolve("testpark_" + i + ".png"));
            shot++;
        } catch (Exception e) {
            GulliverBlocks.LOGGER.error("test park shot {} failed", i, e);
        }
    }
}
