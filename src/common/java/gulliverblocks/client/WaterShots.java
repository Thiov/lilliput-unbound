package gulliverblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The owner's case of play-test 8 as a client picture station (round 12, docs/status/R12-water.md): a normal pond
 * dug into superflat grass, a 1/8 channel dug through the bank east of it (1/8 grass and dirt, the channel two 1/8
 * blocks wide and seven deep through two normal blocks) and a 1/8 bucket of water at the channel's far end. With
 * {@code -Dlilliput_unbound.watershots=true} (gradle {@code -PwaterShots}, {@code scripts/watershots.sh}) the client
 * creates the grass world "watershots", builds the scene, waits for the water, saves
 * {@code screenshots/watershots_<i>.png} from three viewpoints and checks what the client holds where the 1/8 water
 * meets the pond: the channel's floor layer is wet from the pond's side to the far end, and the cells of the pond
 * beside the channel's mouth present water (so the 1/8 water draws no wall towards the pond and its surface meets
 * the pond's). One line "LILLIPUT UNBOUND WATER SHOTS PASS|FAIL", then the game quits.
 */
public final class WaterShots {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.watershots");
    private static final String TAG = "LILLIPUT UNBOUND WATER SHOTS";
    /** The pond: world x X0..X0+2, z Z0-1..Z0+1, in the grass layer y 99 (LatticeGoldenImages.grassWorld). */
    private static final int X0 = 40, Y = 99, Z0 = 40;
    /** The channel's first world cell (the two bank blocks east of the pond's middle row). */
    private static final int CX = X0 + 3;
    private static final int BUILD = 60, SETTLE = 220, PERIOD = 60;
    /** Viewpoints: eye x, y, z and the point looked at. */
    private static final double[][] VIEWS = {
            {CX + 0.55, Y + 1.85, Z0 - 0.55, CX, Y + 0.85, Z0 + 0.5},
            {CX + 3.2, Y + 1.6, Z0 + 0.5, CX - 1.0, Y + 0.85, Z0 + 0.5},
            {CX - 0.2, Y + 3.2, Z0 + 0.6, CX, Y + 0.85, Z0 + 0.5}};
    private static int ticks = -1, shot;
    private static boolean done;
    private static final List<String> FAILS = new ArrayList<>();

    private WaterShots() {}

    public static void tick() {
        if (!ENABLED || done) return;
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) return;
        if (mc.gui.screen() != null) mc.gui.setScreen(null);
        ticks++;
        if (ticks == 0) {
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            server.execute(() -> {
                command(server, "time set noon");
                command(server, "time pause");
                command(server, "weather clear");
                view(server, 0);
            });
        }
        if (ticks == BUILD) server.execute(() -> build(server));
        if (ticks < SETTLE) return;
        int view = (ticks - SETTLE) / PERIOD, phase = (ticks - SETTLE) % PERIOD;
        if (view < VIEWS.length) {
            int v = view;
            if (phase == 0) server.execute(() -> view(server, v));
            if (phase == PERIOD - 1) {
                if (v == 0) checkClient();
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> save(image, v));
            }
            return;
        }
        done = true;
        if (shot != VIEWS.length) FAILS.add("saved " + shot + " of " + VIEWS.length + " pictures");
        GulliverBlocks.LOGGER.info("{} {} {}", TAG, FAILS.isEmpty() ? "PASS" : "FAIL", FAILS);
        mc.stop();
    }

    private static void command(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    private static Cell sub(int wx, int wy, int wz, int dx, int dy, int dz) {
        return new Cell(-3, (wx << 3) + dx, (wy << 3) + dy, (wz << 3) + dz);
    }

    /** Server thread: the pond, the bank of 1/8 grass and dirt with the channel dug through it, the 1/8 bucket of water. */
    private static void build(MinecraftServer server) {
        ServerLevel world = server.overworld();
        LatticeWorld w = LatticeWorld.of(world);
        BlockState water = Blocks.WATER.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
        for (int x = X0; x < CX; x++)
            for (int z = Z0 - 1; z <= Z0 + 1; z++) world.setBlock(new BlockPos(x, Y, z), water, Block.UPDATE_ALL);
        int placed = 0, refused = 0;
        String why = null;
        // no tall plants in the pictures
        for (int x = X0 - 6; x <= CX + 8; x++)
            for (int z = Z0 - 6; z <= Z0 + 6; z++)
                for (int y = Y + 1; y <= Y + 3; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!world.getBlockState(p).isAir()) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
        // the bank's two grass blocks go; 1/8 grass and dirt take their place, the channel left open
        for (int cx = CX; cx < CX + 2; cx++) world.setBlock(new BlockPos(cx, Y, Z0), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (int cx = CX; cx < CX + 2; cx++)
            for (int x = 0; x < 8; x++)
                for (int y = 0; y < 8; y++)
                    for (int z = 0; z < 8; z++) {
                        if (y >= 1 && (z == 3 || z == 4)) continue;
                        Cell c = sub(cx, Y, Z0, x, y, z);
                        String err = w.place(-3, c.x(), c.y(), c.z(), y == 7 ? grass : dirt, true);
                        if (err == null) placed++;
                        else {
                            refused++;
                            why = err;
                        }
                    }
        Cell src = sub(CX + 1, Y, Z0, 6, 1, 3);
        String err = w.place(-3, src.x(), src.y(), src.z(), water, false);
        if (err != null) {
            refused++;
            why = err;
        }
        GulliverBlocks.LOGGER.info("water shots: the scene is built ({} 1/8 blocks, {} refused{})", placed, refused, why == null ? "" : ": " + why);
        if (refused > 0) FAILS.add(refused + " placements refused");
    }

    /** Server thread: the spectating player's eye at view {@code i}, looking at its point. */
    private static void view(MinecraftServer server, int i) {
        ServerPlayer p = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
        if (p == null) return;
        double[] v = VIEWS[i];
        double dx = v[3] - v[0], dy = v[4] - v[1], dz = v[5] - v[2];
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(server.overworld(), v[0], v[1] - p.getEyeHeight(), v[2], Set.of(), yaw, pitch, true);
    }

    /** The client's 1/8 cell (ClientFrames.stored: the state its client lattice level holds there). */
    private static BlockState client(Cell c) {
        return ClientFrames.stored(c);
    }

    private static void checkClient() {
        int wet = 0, firstDry = -1;
        StringBuilder row = new StringBuilder();
        for (int x = 0; x < 16; x++) {
            int cx = CX + (x >> 3);
            for (int z = 3; z <= 4; z++) {
                FluidState f = client(sub(cx, Y, Z0, x & 7, 1, z)).getFluidState();
                if (f.is(FluidTags.WATER)) wet++;
                else if (firstDry < 0) firstDry = x;
            }
            FluidState f = client(sub(cx, Y, Z0, x & 7, 1, 3)).getFluidState();
            row.append(f.isEmpty() ? "." : f.isSource() ? "S" : Integer.toString(f.getAmount()));
        }
        String what = "the client's 1/8 channel is wet from the pond's side to the far end (" + wet + " of 32, first dry at " + firstDry + "; " + row + ")";
        GulliverBlocks.LOGGER.info("water shots: client check {} {}", wet == 32 ? "ok  " : "FAIL", what);
        if (wet != 32) FAILS.add(what);
        // the pond's cells beside the channel's mouth, as the client's 1/8 level holds them: covers presenting water
        int shown = 0, total = 0;
        StringBuilder side = new StringBuilder();
        for (int y = 1; y <= 7; y++)
            for (int z = 3; z <= 4; z++) {
                BlockState s = client(sub(CX - 1, Y, Z0, 7, y, z));
                total++;
                if (LatticeMarkerBlock.is(s) && s.getFluidState().is(FluidTags.WATER)) shown++;
                if (z == 3) side.append(s.getFluidState().isEmpty() ? (LatticeMarkerBlock.is(s) ? "c" : ".")
                        : s.getFluidState().isSource() ? "S" : Integer.toString(s.getFluidState().getAmount()));
            }
        String what2 = "the pond's 1/8 cells beside the channel's mouth present water on the client (" + shown + " of " + total + "; y 1..7: " + side + ")";
        GulliverBlocks.LOGGER.info("water shots: client check {} {}", shown == total ? "ok  " : "FAIL", what2);
        if (shown != total) FAILS.add(what2);
    }

    private static void save(NativeImage image, int i) {
        try (image) {
            Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(dir);
            image.writeToFile(dir.resolve("watershots_" + i + ".png"));
            shot++;
        } catch (Exception e) {
            GulliverBlocks.LOGGER.error("water shot {} failed", i, e);
            FAILS.add("picture " + i + ": " + e);
        }
    }
}
