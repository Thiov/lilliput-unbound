package gulliverblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Shared helpers for rendering contained block states at arbitrary scale. */
public final class RenderUtil {
    private RenderUtil() {}

    private static final java.util.Set<String> REPORTED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Resolve a block-atlas sprite. 26.1's AtlasManager keys sprites by a
     * SpriteId whose atlasLocation is the atlas TEXTURE path
     * (minecraft:textures/atlas/blocks.png = TextureAtlas.LOCATION_BLOCKS),
     * NOT the short atlas id (minecraft:blocks). Using the short id makes
     * both the fast lookup AND the atlasByTexture fallback miss and throws
     * "Invalid atlas id" — the crash this mod hit on first launch.
     */
    public static net.minecraft.client.renderer.texture.TextureAtlasSprite blockSprite(
            net.minecraft.resources.Identifier texture) {
        return net.minecraft.client.Minecraft.getInstance().getAtlasManager()
                .get(new net.minecraft.client.resources.model.sprite.SpriteId(
                        net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS, texture));
    }

    /** Log a render failure once per subject instead of crashing or spamming. */
    public static void logRenderProblem(String subject, Exception ex) {
        if (REPORTED.add(subject)) {
            gulliverblocks.GulliverBlocks.LOGGER.warn("Render problem for {} (suppressed from now on)",
                    subject, ex);
        }
    }

    /**
     * Build the render-state view vanilla uses for "a block that is not
     * really in the world" (same fields the piston renderer fills).
     */
    public static MovingBlockRenderState movingBlock(BlockPos pos, BlockState state, ClientLevel level) {
        return movingBlock(pos, state, level.getBiome(pos), level.cardinalLighting(),
                level.getLightEngine());
    }

    /**
     * Overload with the loop-invariant lookups hoisted: a densely filled host
     * shares one biome / lighting lookup across all its entries instead of
     * re-resolving them (a quart-biome chunk lookup) per sub-block per frame.
     */
    public static MovingBlockRenderState movingBlock(BlockPos pos, BlockState state,
            net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,
            net.minecraft.world.level.CardinalLighting cardinal,
            net.minecraft.world.level.lighting.LevelLightEngine lightEngine) {
        MovingBlockRenderState render = new MovingBlockRenderState();
        render.blockPos = pos;
        render.randomSeedPos = pos;
        render.blockState = state;
        render.biome = biome;
        render.cardinalLighting = cardinal;
        render.lightEngine = lightEngine;
        return render;
    }

    // Exposed-face flags for fluid voxels.
    public static final int F_UP = 1, F_DOWN = 2, F_NORTH = 4, F_SOUTH = 8, F_WEST = 16, F_EAST = 32;

    /**
     * Draw one micro fluid voxel (grid cell ix,iy,iz on the 1/8 grid) with its
     * top at height fraction {@code top} of a cell, only the {@code faces} that
     * are exposed, and the sprite tiled 1:1 across the block so the water/lava
     * texture reads exactly like the real fluid, just smaller.
     */
    public static void fluidVoxel(PoseStack.Pose pose, VertexConsumer c,
                                  int ix, int iy, int iz, float top, int faces,
                                  float wBot, float eBot, float nBot, float sBot,
                                  net.minecraft.client.renderer.texture.TextureAtlasSprite sp,
                                  int color, int light) {
        final double u = 1.0 / 8.0;
        double x0 = ix * u, x1 = (ix + 1) * u;
        double z0 = iz * u, z1 = (iz + 1) * u;
        double y0 = iy * u, y1 = (iy + top) * u;
        // sprite coordinates tiled by grid position (and by height on the sides)
        float ux0 = sp.getU(ix / 8.0F), ux1 = sp.getU((ix + 1) / 8.0F);
        float uz0 = sp.getU(iz / 8.0F), uz1 = sp.getU((iz + 1) / 8.0F);
        float vz0 = sp.getV(iz / 8.0F), vz1 = sp.getV((iz + 1) / 8.0F);
        if ((faces & F_UP) != 0) {
            quad(pose, c, color, light, 0, 1, 0,
                    (float) x0, (float) y1, (float) z0, (float) x0, (float) y1, (float) z1,
                    (float) x1, (float) y1, (float) z1, (float) x1, (float) y1, (float) z0,
                    ux0, vz0, ux1, vz1);
        }
        if ((faces & F_DOWN) != 0) {
            quad(pose, c, color, light, 0, -1, 0,
                    (float) x0, (float) y0, (float) z1, (float) x0, (float) y0, (float) z0,
                    (float) x1, (float) y0, (float) z0, (float) x1, (float) y0, (float) z1,
                    ux0, vz0, ux1, vz1);
        }
        // Side faces span only the band this voxel's fluid stands ABOVE its
        // neighbour's — culling a whole side just because a neighbour has some
        // fluid leaves an open slit wherever the levels differ (the sim makes a
        // decreasing gradient, so that was nearly every interior boundary).
        if ((faces & F_NORTH) != 0) {
            double ya = (iy + nBot) * u;
            quad(pose, c, color, light, 0, 0, -1,
                    (float) x1, (float) y1, (float) z0, (float) x1, (float) ya, (float) z0,
                    (float) x0, (float) ya, (float) z0, (float) x0, (float) y1, (float) z0,
                    ux0, sp.getV((iy + nBot) / 8.0F), ux1, sp.getV((iy + top) / 8.0F));
        }
        if ((faces & F_SOUTH) != 0) {
            double ya = (iy + sBot) * u;
            quad(pose, c, color, light, 0, 0, 1,
                    (float) x0, (float) y1, (float) z1, (float) x0, (float) ya, (float) z1,
                    (float) x1, (float) ya, (float) z1, (float) x1, (float) y1, (float) z1,
                    ux0, sp.getV((iy + sBot) / 8.0F), ux1, sp.getV((iy + top) / 8.0F));
        }
        if ((faces & F_WEST) != 0) {
            double ya = (iy + wBot) * u;
            quad(pose, c, color, light, -1, 0, 0,
                    (float) x0, (float) y1, (float) z0, (float) x0, (float) ya, (float) z0,
                    (float) x0, (float) ya, (float) z1, (float) x0, (float) y1, (float) z1,
                    uz0, sp.getV((iy + wBot) / 8.0F), uz1, sp.getV((iy + top) / 8.0F));
        }
        if ((faces & F_EAST) != 0) {
            double ya = (iy + eBot) * u;
            quad(pose, c, color, light, 1, 0, 0,
                    (float) x1, (float) y1, (float) z1, (float) x1, (float) ya, (float) z1,
                    (float) x1, (float) ya, (float) z0, (float) x1, (float) y1, (float) z0,
                    uz0, sp.getV((iy + eBot) / 8.0F), uz1, sp.getV((iy + top) / 8.0F));
        }
    }

    /** Emit an axis-aligned textured box (local coords) into a vertex consumer. */
    public static void box(PoseStack.Pose pose, VertexConsumer consumer, AABB b,
                           float u0, float v0, float u1, float v1,
                           int color, int light) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        // up
        quad(pose, consumer, color, light, 0, 1, 0,
                x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1);
        // down
        quad(pose, consumer, color, light, 0, -1, 0,
                x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1);
        // north
        quad(pose, consumer, color, light, 0, 0, -1,
                x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, u0, v0, u1, v1);
        // south
        quad(pose, consumer, color, light, 0, 0, 1,
                x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, u0, v0, u1, v1);
        // west
        quad(pose, consumer, color, light, -1, 0, 0,
                x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, u0, v0, u1, v1);
        // east
        quad(pose, consumer, color, light, 1, 0, 0,
                x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, u0, v0, u1, v1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer consumer, int color, int light,
                             float nx, float ny, float nz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1) {
        vertex(pose, consumer, ax, ay, az, u0, v0, color, light, nx, ny, nz);
        vertex(pose, consumer, bx, by, bz, u0, v1, color, light, nx, ny, nz);
        vertex(pose, consumer, cx, cy, cz, u1, v1, color, light, nx, ny, nz);
        vertex(pose, consumer, dx, dy, dz, u1, v0, color, light, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer consumer,
                               float x, float y, float z, float u, float v,
                               int color, int light, float nx, float ny, float nz) {
        consumer.addVertex(pose, x, y, z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
