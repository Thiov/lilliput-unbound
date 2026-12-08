package gulliverblocks.client;

import gulliverblocks.GBConfig;
import net.minecraft.world.phys.AABB;

/**
 * The config's {@code latticeRenderDistance} (DESIGN.md 19): sections of
 * lattices finer than the world are drawn only within that many world
 * chunks of the camera (horizontally, to the section's nearest point).
 * Big blocks (lattices above 0) are always drawn: their world cells are
 * invisible covers, so leaving them out would open holes in the world.
 */
public final class LatticeRenderDistance {
    private LatticeRenderDistance() {}

    /** Whether a point range [min, max] on each axis lies farther than {@code chunks} world chunks from the camera. */
    public static boolean beyond(int lattice, int chunks, double minX, double minZ, double maxX, double maxZ, double camX, double camZ) {
        if (lattice >= 0) return false;
        double dx = Math.max(0.0D, Math.max(minX - camX, camX - maxX));
        double dz = Math.max(0.0D, Math.max(minZ - camZ, camZ - maxZ));
        double limit = chunks * 16.0D;
        return dx * dx + dz * dz > limit * limit;
    }

    static boolean beyond(int lattice, AABB box, double camX, double camZ) {
        return beyond(lattice, GBConfig.INSTANCE.latticeRenderDistance, box.minX, box.minZ, box.maxX, box.maxZ, camX, camZ);
    }
}
