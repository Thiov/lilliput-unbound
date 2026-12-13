//#if MC >= 26.3
package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GulliverBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A look at the owner's showcase world (debug/ShowcaseWorld, round 12): with
 * {@code -Dlilliput_unbound.showworld.shots=true} the client opens a copy of the world, reads the viewpoints the
 * builder wrote ({@code showcase-shots.txt}: name, x, y, z, yaw, pitch, field of view), flies to each as a
 * spectator at noon, saves {@code screenshots/showworld_<nn>_<name>.png} and quits. The copy for the owner is never
 * opened.
 */
public final class ShowcaseWorldShots {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.showworld.shots");
    private static final int FIRST_WAIT = 300, WAIT = 110;
    private static int ticks = -1, shot, view, phase;
    private static final List<String[]> VIEWS = new ArrayList<>();

    private ShowcaseWorldShots() {}

    public static void tick() {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || server == null) return; // scripts/showcase-world.sh turns the first-start screens off
        if (mc.gui.screen() != null) mc.gui.setScreen(null);
        ticks++;
        if (ticks == 0) {
            try {
                for (String line : Files.readAllLines(server.getWorldPath(LevelResource.ROOT).resolve("showcase-shots.txt"), StandardCharsets.UTF_8))
                    if (!line.isBlank()) VIEWS.add(line.trim().split(" "));
            } catch (Exception e) {
                GulliverBlocks.LOGGER.error("showcase world shots: no viewpoints", e);
            }
            String only = System.getProperty("lilliput_unbound.showworld.only", "");
            if (!only.isEmpty()) VIEWS.removeIf(v -> !(("," + only + ",").contains("," + v[0] + ",")));
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            mc.options.renderDistance().set(16);
            server.execute(() -> {
                run(server, "gamemode spectator @a");
                run(server, "time set 6000");
                run(server, "gamerule advance_time false");
                run(server, "weather clear");
            });
            phase = 0;
            return;
        }
        if (view >= VIEWS.size()) {
            if (phase++ == 20) {
                GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND SHOWWORLD SHOTS DONE ({} of {})", shot, VIEWS.size());
                mc.stop();
            }
            return;
        }
        String[] v = VIEWS.get(view);
        int wait = view == 0 ? FIRST_WAIT : WAIT;
        if (phase == 0) {
            mc.options.fov().set(Integer.parseInt(v[6]));
            String cmd = String.format(Locale.ROOT, "tp @a %s %s %s %s %s", v[1], v[2], v[3], v[4], v[5]);
            server.execute(() -> run(server, cmd));
        }
        if (phase == wait) {
            int i = view;
            String name = v[0];
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> save(image, i, name));
        }
        if (++phase > wait + 4) {
            phase = 0;
            view++;
        }
    }

    private static void run(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    private static void save(NativeImage image, int i, String name) {
        try (image) {
            Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            image.writeToFile(dir.resolve(String.format(Locale.ROOT, "showworld_%02d_%s.png", i, name)));
            shot++;
        } catch (Exception e) {
            GulliverBlocks.LOGGER.error("showcase world shot {} failed", name, e);
        }
    }
}
//#endif
