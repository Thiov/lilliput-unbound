//#if MC >= 26.3
package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GulliverBlocks;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Store-page pictures (docs/status/R12-gallery.md, {@code scripts/gallery.sh}): a client that opens the singleplayer
 * world "gallery" (normal world generation, the seed of {@code -Dlilliput_unbound.gallery.seed}) and runs a plan, one
 * command per line, from the file named by {@code -Dlilliput_unbound.gallery=/abs/plan}: server commands, waits, a free
 * camera, the camera type, the HUD, keys held or clicked for the player, and screenshots of the finished frame (the
 * game's own render target: a 960 x 540 window on a Retina screen gives 1920 x 1080). A plan that ends with {@code repl}
 * (or the value {@code repl}) keeps the game open and runs every file that appears in {@code <game dir>/gallery/inbox},
 * so shots can be framed one at a time; answers and the server's command feedback go to {@code gallery/out.txt}.
 * Does nothing unless the property is set.
 *
 * <pre>
 * wait N | settle [max]           ticks; until the chunk meshing queue stayed empty for 20 ticks (at most max)
 * cmd C | qcmd C                  a server command (feedback in out.txt | silent); consecutive ones run in one go
 * cam X Y Z YAW PITCH | camat X Y Z TX TY TZ | cam off
 * campl DX DY DZ TDX TDY TDZ      camera and target relative to the player's feet
 * campy R U F TR TU TF            the same in the player's view frame (right, up, forward)
 * fov F | view first|back|front | hud on|off | gui N | render N
 * hide on|off                     the local player is not drawn (its body, held items, shadow): a frame without it
 * look YAW PITCH | lookat X Y Z   the player's own view (the server follows)
 * key NAME down|up|click          use, attack, forward, back, left, right, jump, sneak, sprint or a mapping name
 * pulse NAME ON OFF | pulse off   hold a key ON ticks out of every ON + OFF (a slower walk or glide)
 * slot N | screen keep|close | starter METHOD [INT]   (Gulliver's starter screen, by reflection)
 * mouse FX FY | mouse off         where screens think the mouse is, as fractions of the window (MixinMouseHandlerGallery)
 * shot NAME | burst NAME COUNT EVERY   PNGs in gallery/shots, each with NAME.txt (camera and player at the frame)
 * probe X Z | where | log TEXT | exec FILE (relative: to the plan's folder) | ack ID | repl | quit
 * anchor X Y Z | tpa DX DY DZ [YAW PITCH] | cama DX DY DZ TDX TDY TDZ   relative to the anchor (set by any answer
 *                                 "at [x, y, z]", e.g. locate, at the ground height there)
 * newworld SEED                   leave, create and enter the world "gallery_SEED" (scouting seeds)
 * tpg X Z DY [YAW PITCH] | setg X Z DY STATE | sumg X Z DY TYPE [NBT] | camg X Z H TX TZ TH
 *                                 the same on the ground (the first free block above it, plants don't count)
 * </pre>
 */
public final class GalleryShots {
    public static final @Nullable String PLAN = System.getProperty("lilliput_unbound.gallery");
    public static final boolean ENABLED = PLAN != null && !PLAN.isBlank();
    static final String TAG = "LILLIPUT UNBOUND GALLERY";

    public record Shot(double x, double y, double z, float yaw, float pitch) {}

    private static final Deque<String> QUEUE = new ArrayDeque<>();
    private static int ticks, waitTicks, settleQuiet, settleMax, settleRadius, pendingWrites;
    /** The last position a command answered with ("... at [x, y, z]", e.g. locate), its ground height: tpa and cama go from it. */
    private static volatile double anchorX, anchorY, anchorZ;
    private static boolean started, repl, keepScreens, settling, quitting, serverBusy;
    private static @Nullable Path dir;
    /** Free camera: 0 off, 1 fixed, 2 relative to the player's feet, 3 in the player's view frame. */
    private static int camMode;
    private static double[] cam = new double[6];
    private static float camYaw, camPitch;
    public static float fov;
    /** The local player is not drawn (MixinEntityRenderDispatcherGallery): the "without" frame of a pair (D464). */
    public static boolean hideSelf;
    /** A key held for pulseOn ticks out of every pulseOn + pulseOff (a slower walk or glide), or null. */
    private static @Nullable KeyMapping pulseKey;
    private static int pulseOn, pulseOff;
    /** Where screens think the mouse is (MixinMouseHandlerGallery), as fractions of the window; negative: the real mouse. */
    public static double mouseX = -1.0D, mouseY = -1.0D;
    /** Screenshots waiting for frames: name, frames still to render before the capture. */
    private static final List<Object[]> SHOTS = new ArrayList<>();
    private static int burstLeft, burstEvery, burstNext, burstIndex;
    private static String burstName = "";

    private GalleryShots() {}

    // ------------------------------------------------------------------ hooks

    /** Every client tick (MixinMinecraftGallery). */
    public static void tick() {
        if (!ENABLED || quitting) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return;
        if (!keepScreens && mc.gui.screen() != null) mc.gui.setScreen(null);
        ticks++;
        if (!started) {
            if (ticks < 40) return;
            started = true;
            dir = mc.gameDirectory.toPath().resolve("gallery");
            try {
                Files.createDirectories(dir.resolve("inbox"));
                Files.createDirectories(dir.resolve("shots"));
                Files.createDirectories(dir.resolve("ack"));
            } catch (IOException e) {
                GulliverBlocks.LOGGER.error("gallery: no directory {}", dir, e);
            }
            if ("repl".equals(PLAN.trim())) repl = true;
            else load(Path.of(PLAN.trim()), false);
            out("gallery: started (" + (repl ? "repl" : PLAN) + ")");
        }
        if (pulseKey != null) pulseKey.setDown(ticks % (pulseOn + pulseOff) < pulseOn);
        if (repl && QUEUE.isEmpty() && waitTicks == 0 && !busy()) poll();
        if (burstLeft > 0 && ticks >= burstNext && SHOTS.isEmpty()) {
            SHOTS.add(new Object[]{String.format(Locale.ROOT, "%s_%02d", burstName, burstIndex++), 2});
            burstLeft--;
            burstNext = ticks + burstEvery;
        }
        if (waitTicks > 0) {
            waitTicks--;
            return;
        }
        if (settling) {
            settleMax--;
            settleQuiet = mc.levelRenderer.hasRenderedAllSections() && chunksAround(mc, settleRadius) ? settleQuiet + 1 : 0;
            if (settleQuiet < 20 && settleMax > 0) return;
            settling = false;
            out("gallery: settled" + (settleMax <= 0 ? " (gave up waiting)" : ""));
        }
        int budget = 400;
        while (!QUEUE.isEmpty() && waitTicks == 0 && !settling && !busy() && budget-- > 0) {
            String line = QUEUE.poll().trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            try {
                if (line.startsWith("cmd ") || line.startsWith("qcmd ")) {
                    List<String> batch = new ArrayList<>();
                    batch.add(line);
                    while (!QUEUE.isEmpty() && (QUEUE.peek().trim().startsWith("cmd ") || QUEUE.peek().trim().startsWith("qcmd "))) batch.add(QUEUE.poll().trim());
                    serverBusy = true;
                    server.execute(() -> {
                        try {
                            for (String c : batch) command(server, c.substring(c.indexOf(' ') + 1), c.startsWith("cmd "));
                        } finally {
                            serverBusy = false;
                        }
                    });
                    continue;
                }
                run(mc, server, line);
            } catch (RuntimeException e) {
                out("gallery: FAILED '" + line + "': " + e);
            }
        }
        if (!repl && QUEUE.isEmpty() && waitTicks == 0 && !settling && !busy() && !quitting) {
            out(TAG + " DONE");
            quit(mc);
        }
    }

    private static boolean busy() {
        return serverBusy || !SHOTS.isEmpty() || burstLeft > 0 || pendingWrites > 0;
    }

    /** After the game renderer finished a frame (MixinMinecraftGallery): capture a pending shot once enough frames went by. */
    public static void afterRender(Minecraft mc) {
        if (!ENABLED || SHOTS.isEmpty()) return;
        Object[] s = SHOTS.get(0);
        int left = (Integer) s[1];
        if (left > 0) {
            s[1] = left - 1;
            return;
        }
        SHOTS.remove(0);
        String name = (String) s[0];
        pendingWrites++;
        sidecar(mc, name);
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> save(image, name));
    }

    /**
     * Next to every shot, NAME.txt: the camera of the frame (position, yaw, pitch, vertical field of view) and the
     * player's feet and height, so a script can find the player in the picture (composite.py, D464).
     */
    private static void sidecar(Minecraft mc, String name) {
        net.minecraft.client.Camera c = mc.gameRenderer.mainCamera();
        LocalPlayer p = mc.player;
        float f = fov > 0.0F ? fov : mc.options.fov().get().floatValue();
        String text = String.format(Locale.ROOT, "camera %.4f %.4f %.4f %.3f %.3f %.3f%n", c.position().x, c.position().y, c.position().z,
                c.yRot(), c.xRot(), f) + (p == null ? "" : String.format(Locale.ROOT, "player %.4f %.4f %.4f %.4f %.4f%n", p.getX(), p.getY(),
                p.getZ(), p.getBbHeight(), p.getBbWidth()));
        try {
            Files.writeString(dir.resolve("shots").resolve(name + ".txt"), text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            out("gallery: sidecar " + name + " not written: " + e);
        }
    }

    private static void save(NativeImage image, String name) {
        try (image) {
            Path file = dir.resolve("shots").resolve(name + ".png");
            image.writeToFile(file);
            out("gallery: shot " + name + " " + image.getWidth() + "x" + image.getHeight());
        } catch (Exception e) {
            out("gallery: shot " + name + " FAILED: " + e);
        } finally {
            pendingWrites--;
        }
    }

    /** The camera of this frame (MixinCameraGallery), or null for the game's own. */
    public static @Nullable Shot shot(float pt) {
        if (!ENABLED || camMode == 0) return null;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (camMode == 1) return new Shot(cam[0], cam[1], cam[2], camYaw, camPitch);
        if (p == null) return null;
        Vec3 feet = new Vec3(Mth.lerp(pt, p.xo, p.getX()), Mth.lerp(pt, p.yo, p.getY()), Mth.lerp(pt, p.zo, p.getZ()));
        Vec3 from, to;
        if (camMode == 2) {
            from = feet.add(cam[0], cam[1], cam[2]);
            to = feet.add(cam[3], cam[4], cam[5]);
        } else {
            float yaw = p.getViewYRot(pt) * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(yaw), 0.0D, Mth.cos(yaw)), right = new Vec3(-fwd.z, 0.0D, fwd.x);
            from = feet.add(right.scale(cam[0])).add(0.0D, cam[1], 0.0D).add(fwd.scale(cam[2]));
            to = feet.add(right.scale(cam[3])).add(0.0D, cam[4], 0.0D).add(fwd.scale(cam[5]));
        }
        float[] r = look(from, to);
        return new Shot(from.x, from.y, from.z, r[0], r[1]);
    }

    // ------------------------------------------------------------------ commands

    private static void run(Minecraft mc, MinecraftServer server, String line) {
        String[] a = line.split("\\s+");
        LocalPlayer p = mc.player;
        switch (a[0]) {
            case "wait" -> waitTicks = Integer.parseInt(a[1]);
            case "settle" -> {
                settling = true;
                settleQuiet = 0;
                settleMax = a.length > 1 ? Integer.parseInt(a[1]) : 600;
                settleRadius = a.length > 2 ? Integer.parseInt(a[2]) : 5;
            }
            case "anchor" -> {
                anchorX = d(a[1]);
                anchorY = d(a[2]);
                anchorZ = d(a[3]);
            }
            case "tpa" -> {
                String c = String.format(Locale.ROOT, "tp @p %.3f %.3f %.3f %s %s", anchorX + d(a[1]), anchorY + d(a[2]), anchorZ + d(a[3]),
                        a.length > 4 ? a[4] : "~", a.length > 5 ? a[5] : "~");
                serverBusy = true;
                server.execute(() -> {
                    try {
                        command(server, c, true);
                    } finally {
                        serverBusy = false;
                    }
                });
            }
            case "cama" -> {
                camMode = 1;
                Vec3 from = new Vec3(anchorX + d(a[1]), anchorY + d(a[2]), anchorZ + d(a[3]));
                float[] r = look(from, new Vec3(anchorX + d(a[4]), anchorY + d(a[5]), anchorZ + d(a[6])));
                cam = new double[]{from.x, from.y, from.z, 0, 0, 0};
                camYaw = r[0];
                camPitch = r[1];
            }
            case "tpg", "setg", "sumg", "camg" -> ground(server, a, line);
            case "newworld" -> {
                newWorld(mc, a[1]);
                waitTicks = 60; // counted once the new world is joined
            }
            case "cam" -> {
                if (a[1].equals("off")) camMode = 0;
                else {
                    camMode = 1;
                    cam = new double[]{d(a[1]), d(a[2]), d(a[3]), 0, 0, 0};
                    camYaw = (float) d(a[4]);
                    camPitch = (float) d(a[5]);
                }
            }
            case "camat" -> {
                camMode = 1;
                Vec3 from = new Vec3(d(a[1]), d(a[2]), d(a[3]));
                float[] r = look(from, new Vec3(d(a[4]), d(a[5]), d(a[6])));
                cam = new double[]{from.x, from.y, from.z, 0, 0, 0};
                camYaw = r[0];
                camPitch = r[1];
            }
            case "campl", "campy" -> {
                camMode = a[0].equals("campl") ? 2 : 3;
                cam = new double[]{d(a[1]), d(a[2]), d(a[3]), d(a[4]), d(a[5]), d(a[6])};
            }
            case "fov" -> fov = (float) d(a[1]);
            case "hide" -> hideSelf = a[1].equals("on");
            case "view" -> mc.options.setCameraType(switch (a[1]) {
                case "back" -> CameraType.THIRD_PERSON_BACK;
                case "front" -> CameraType.THIRD_PERSON_FRONT;
                default -> CameraType.FIRST_PERSON;
            });
            case "hud" -> {
                boolean hide = a[1].equals("off");
                if (mc.gui.hud.isHidden() != hide) mc.gui.hud.toggle();
            }
            case "gui" -> {
                mc.options.guiScale().set(Integer.parseInt(a[1]));
                mc.resizeGui();
            }
            case "render" -> mc.options.renderDistance().set(Integer.parseInt(a[1]));
            case "look" -> rotate(p, (float) d(a[1]), (float) d(a[2]));
            case "lookat" -> {
                float[] r = look(p.getEyePosition(), new Vec3(d(a[1]), d(a[2]), d(a[3])));
                rotate(p, r[0], r[1]);
            }
            case "key" -> key(mc, a[1], a[2]);
            case "pulse" -> {
                if (pulseKey != null) pulseKey.setDown(false);
                pulseKey = a[1].equals("off") ? null : mapping(mc, a[1]);
                if (pulseKey != null) {
                    pulseOn = Integer.parseInt(a[2]);
                    pulseOff = Integer.parseInt(a[3]);
                }
            }
            case "slot" -> p.getInventory().setSelectedSlot(Integer.parseInt(a[1]));
            case "screen" -> keepScreens = a[1].equals("keep");
            case "mouse" -> {
                if (a[1].equals("off")) mouseX = mouseY = -1.0D;
                else {
                    mouseX = d(a[1]);
                    mouseY = d(a[2]);
                }
            }
            case "starter" -> starter(mc, a);
            case "shot" -> SHOTS.add(new Object[]{a[1], 2});
            case "burst" -> {
                burstName = a[1];
                burstLeft = Integer.parseInt(a[2]);
                burstEvery = Integer.parseInt(a[3]);
                burstIndex = 0;
                burstNext = ticks;
            }
            case "probe" -> {
                int x = Integer.parseInt(a[1]), z = Integer.parseInt(a[2]);
                serverBusy = true;
                server.execute(() -> {
                    try {
                        probe(server.overworld(), x, z);
                    } finally {
                        serverBusy = false;
                    }
                });
            }
            case "where" -> out(String.format(Locale.ROOT, "gallery: player at %.3f %.3f %.3f yaw %.1f pitch %.1f, %s, height %.3f",
                    p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), mc.options.getCameraType(), p.getBbHeight()));
            case "log" -> out("gallery: " + line.substring(4));
            case "exec" -> {
                Path f = Path.of(line.substring(5).trim());
                load(f.isAbsolute() || "repl".equals(PLAN.trim()) ? f : Path.of(PLAN.trim()).toAbsolutePath().getParent().resolve(f), true);
            }
            case "ack" -> {
                try {
                    Files.writeString(dir.resolve("ack").resolve(a[1]), "ok\n", StandardCharsets.UTF_8);
                } catch (IOException e) {
                    out("gallery: ack " + a[1] + " not written: " + e);
                }
            }
            case "repl" -> repl = true;
            case "quit" -> {
                out(TAG + " DONE");
                quit(mc);
            }
            default -> out("gallery: unknown command '" + line + "'");
        }
    }

    private static void quit(Minecraft mc) {
        quitting = true;
        fov = 0.0F;
        pulseKey = null;
        camMode = 0;
        for (KeyMapping k : mc.options.keyMappings) k.setDown(false);
        mc.stop();
    }

    private static void rotate(LocalPlayer p, float yaw, float pitch) {
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.setYHeadRot(yaw);
        p.yBodyRot = yaw;
        p.yBodyRotO = yaw;
    }

    private static void key(Minecraft mc, String name, String how) {
        KeyMapping k = mapping(mc, name);
        if (k == null) {
            out("gallery: no key " + name);
            return;
        }
        switch (how) {
            case "down" -> k.setDown(true);
            case "up" -> k.setDown(false);
            default -> KeyMapping.click(k.getDefaultKey());
        }
    }

    private static @Nullable KeyMapping mapping(Minecraft mc, String name) {
        return switch (name) {
            case "use" -> mc.options.keyUse;
            case "attack" -> mc.options.keyAttack;
            case "forward" -> mc.options.keyUp;
            case "back" -> mc.options.keyDown;
            case "left" -> mc.options.keyLeft;
            case "right" -> mc.options.keyRight;
            case "jump" -> mc.options.keyJump;
            case "sneak" -> mc.options.keyShift;
            case "sprint" -> mc.options.keySprint;
            default -> Arrays.stream(mc.options.keyMappings).filter(m -> m.getName().equals(name)).findFirst().orElse(null);
        };
    }

    /** Gulliver's starter-size picker by reflection (Lilliput doesn't compile against Gulliver's client classes). */
    private static void starter(Minecraft mc, String[] a) {
        Screen s = mc.gui.screen();
        if (s == null) {
            out("gallery: starter: no screen open");
            return;
        }
        try {
            java.lang.reflect.Method m = a.length > 2 ? s.getClass().getDeclaredMethod(a[1], int.class) : s.getClass().getDeclaredMethod(a[1]);
            m.setAccessible(true);
            if (a.length > 2) m.invoke(s, Integer.parseInt(a[2]));
            else m.invoke(s);
            out("gallery: starter " + a[1] + " on " + s.getClass().getName());
        } catch (ReflectiveOperationException e) {
            out("gallery: starter " + a[1] + " failed on " + s.getClass().getName() + ": " + e);
        }
    }

    /** The first free y above the ground (leaves and plants don't count) at x z, the chunk generated if it isn't. */
    private static int groundAt(ServerLevel level, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        level.getChunk(bx >> 4, bz >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
    }

    /**
     * Ground-relative commands, worked out on the server: {@code tpg X Z DY [YAW PITCH]} puts the player DY above the
     * ground, {@code setg X Z DY STATE} sets a block, {@code sumg X Z DY TYPE [NBT]} summons an entity there, {@code camg
     * X Z H TX TZ TH} puts the camera H above the ground at X Z, looking at a point TH above the ground at TX TZ.
     */
    private static void ground(MinecraftServer server, String[] a, String line) {
        double x = d(a[1]), z = d(a[2]);
        serverBusy = true;
        server.execute(() -> {
            try {
                ServerLevel level = server.overworld();
                double y = groundAt(level, x, z) + d(a[3]);
                String[] rest = line.split("\\s+", 5);
                switch (a[0]) {
                    case "tpg" -> command(server, String.format(Locale.ROOT, "tp @p %.3f %.3f %.3f %s %s", x, y, z, a.length > 4 ? a[4] : "~",
                            a.length > 5 ? a[5] : "~"), true);
                    case "setg" -> command(server, String.format(Locale.ROOT, "setblock %d %d %d %s", Mth.floor(x), Mth.floor(y), Mth.floor(z), rest[4]),
                            true);
                    case "sumg" -> command(server, String.format(Locale.ROOT, "summon %s %.3f %.3f %.3f %s", a[4], x, y, z,
                            line.split("\\s+", 6).length > 5 ? line.split("\\s+", 6)[5] : ""), true);
                    default -> {
                        double tx = d(a[4]), tz = d(a[5]), ty = groundAt(level, tx, tz) + d(a[6]);
                        Vec3 from = new Vec3(x, y, z);
                        float[] r = look(from, new Vec3(tx, ty, tz));
                        cam = new double[]{x, y, z, 0, 0, 0};
                        camYaw = r[0];
                        camPitch = r[1];
                        camMode = 1;
                        out(String.format(Locale.ROOT, "gallery: camera %.2f %.2f %.2f yaw %.1f pitch %.1f", x, y, z, r[0], r[1]));
                    }
                }
            } finally {
                serverBusy = false;
            }
        });
    }

    private static void probe(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        BlockPos top = new BlockPos(x, surface - 1, z);
        out(String.format(Locale.ROOT, "gallery: probe %d %d: surface %d (%s), ground %d, floor %d, biome %s", x, z, surface,
                level.getBlockState(top).getBlock().getDescriptionId(), ground, floor, level.getBiome(top).getRegisteredName()));
    }

    private static void command(MinecraftServer server, String cmd, boolean feedback) {
        CommandSourceStack src = server.createCommandSourceStack();
        src = feedback ? src.withSource(OUT) : src.withSuppressedOutput();
        server.getCommands().performPrefixedCommand(src, cmd);
    }

    /** The server's answers to the plan's commands, into out.txt. */
    private static final CommandSource OUT = new CommandSource() {
        @Override
        public void sendSystemMessage(Component message) {
            String text = message.getString();
            out("gallery: > " + text);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("at \\[(-?\\d+), [^,\\]]+, (-?\\d+)\\]").matcher(text);
            MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
            if (m.find() && server != null) {
                int x = Integer.parseInt(m.group(1)), z = Integer.parseInt(m.group(2));
                anchorX = x + 0.5D;
                anchorZ = z + 0.5D;
                server.overworld().getChunk(x >> 4, z >> 4); // generated now: the height of an unloaded chunk is the world's bottom
                anchorY = server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                out(String.format(Locale.ROOT, "gallery: anchor %.1f %.1f %.1f", anchorX, anchorY, anchorZ));
            }
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    };

    /** Whether the client has the chunks within r chunks of the camera (or the player). */
    private static boolean chunksAround(Minecraft mc, int r) {
        Shot s = shot(1.0F);
        double x = s != null ? s.x() : mc.player.getX(), z = s != null ? s.z() : mc.player.getZ();
        int cx = Mth.floor(x) >> 4, cz = Mth.floor(z) >> 4;
        for (int i = -r; i <= r; i++)
            for (int j = -r; j <= r; j++)
                if (!mc.level.getChunkSource().hasChunk(cx + i, cz + j)) return false;
        return true;
    }

    /** Leaves the world and creates "gallery_<seed>" (scouting seeds in one session); the plan goes on in the new world. */
    private static void newWorld(Minecraft mc, String seed) {
        out("gallery: new world, seed " + seed);
        camMode = 0;
        for (KeyMapping k : mc.options.keyMappings) k.setDown(false);
        ticks = 0;
        worldSeed = seed;
        mc.disconnectFromWorld(Component.literal("gallery: next seed"));
        createWorld(mc, "gallery_" + seed.replaceAll("[^A-Za-z0-9_-]", "_"));
    }

    private static @Nullable String worldSeed;

    // ------------------------------------------------------------------ files

    private static void load(Path file, boolean front) {
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            List<String> l = lines.toList();
            if (front) for (int i = l.size() - 1; i >= 0; i--) QUEUE.addFirst(l.get(i));
            else QUEUE.addAll(l);
            out("gallery: " + l.size() + " lines from " + file);
        } catch (IOException e) {
            out("gallery: plan " + file + " not read: " + e);
        }
    }

    /** Runs the next file of the inbox (name order), then deletes it. */
    private static void poll() {
        if (dir == null) return;
        try (Stream<Path> files = Files.list(dir.resolve("inbox"))) {
            Path next = files.filter(f -> f.getFileName().toString().endsWith(".txt")).sorted().findFirst().orElse(null);
            if (next == null) return;
            List<String> l = Files.readAllLines(next, StandardCharsets.UTF_8);
            Files.delete(next);
            QUEUE.addAll(l);
        } catch (IOException e) {
            out("gallery: inbox: " + e);
        }
    }

    static synchronized void out(String line) {
        GulliverBlocks.LOGGER.info(line);
        if (dir == null) return;
        try {
            Files.writeString(dir.resolve("out.txt"), line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    private static double d(String s) {
        return Double.parseDouble(s);
    }

    private static float[] look(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        return new float[]{yaw, pitch};
    }

    // ------------------------------------------------------------------ the world

    /** Creates the gallery world when quick play asks for it and it doesn't exist (MixinQuickPlayGallery): normal generation, the seed. */
    public static boolean createWorld(Minecraft mc, @Nullable String id) {
        if (!ENABLED || id == null || !id.startsWith("gallery") || mc.getLevelSource().levelExists(id)) return false;
        String s = worldSeed != null ? worldSeed : System.getProperty("lilliput_unbound.gallery.seed", "gallery").trim();
        long seed;
        try {
            seed = Long.parseLong(s);
        } catch (NumberFormatException e) {
            seed = s.hashCode();
        }
        net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(id, net.minecraft.world.level.GameType.CREATIVE,
                net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT, true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
        GulliverBlocks.LOGGER.info("gallery: creating world {} with seed {}", id, seed);
        mc.createWorldOpenFlows().createFreshLevel(id, settings, new net.minecraft.world.level.levelgen.WorldOptions(seed, true, false),
                net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, new net.minecraft.client.gui.screens.TitleScreen());
        return true;
    }
}
//#endif
