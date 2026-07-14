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

    /**
     * Build the render-state view vanilla uses for "a block that is not
     * really in the world" (same fields the piston renderer fills).
     */
    public static MovingBlockRenderState movingBlock(BlockPos pos, BlockState state, ClientLevel level) {
        MovingBlockRenderState render = new MovingBlockRenderState();
        render.blockPos = pos;
        render.randomSeedPos = pos;
        render.blockState = state;
        render.biome = level.getBiome(pos);
        render.cardinalLighting = level.cardinalLighting();
        render.lightEngine = level.getLightEngine();
        return render;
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
