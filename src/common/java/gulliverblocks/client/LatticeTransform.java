package gulliverblocks.client;

/**
 * Where a lattice level's blocks are in the world (DESIGN.md 14.2): level
 * position L is world position {@code scale * (L + a)}, with scale = 2^k
 * and a the level's anchor: for a fine lattice's tile x (and z)
 * {@code tile * 2^24 + 2^23} (D34), for every level y the yOffset of D16.
 * Pure arithmetic, unit-tested.
 *
 * Drawing keeps float precision near the camera however far the level's
 * origin is: vertices are placed relative to the camera's own level cell
 * Q (integers, exact), and the remaining offset {@link Camera#rx} etc. is
 * smaller than one cell.
 */
public record LatticeTransform(int lattice, double scale, double ax, double ay, double az) {
    public static final int TILE_BITS = 24;

    public static LatticeTransform of(int k, int tileX, int tileZ, int yOffset) {
        double ax = 0, az = 0;
        if (k < 0) {
            ax = (double) tileX * (1 << TILE_BITS) + (1 << (TILE_BITS - 1));
            az = (double) tileZ * (1 << TILE_BITS) + (1 << (TILE_BITS - 1));
        }
        return new LatticeTransform(k, Math.scalb(1.0D, k), ax, yOffset, az);
    }

    public double toWorldX(double levelX) {
        return scale * (levelX + ax);
    }

    public double toWorldY(double levelY) {
        return scale * (levelY + ay);
    }

    public double toWorldZ(double levelZ) {
        return scale * (levelZ + az);
    }

    public double toLevelX(double worldX) {
        return worldX / scale - ax;
    }

    public double toLevelY(double worldY) {
        return worldY / scale - ay;
    }

    public double toLevelZ(double worldZ) {
        return worldZ / scale - az;
    }

    /**
     * The camera seen from this level: its level cell (qx, qy, qz) and the
     * world offset (rx, ry, rz) from the camera to that cell's corner, so
     * world(L) - camera = scale * (L - Q) + r exactly. Each r component lies in
     * (-scale, 0].
     */
    public record Camera(int qx, int qy, int qz, float rx, float ry, float rz) {
    }

    public Camera camera(double camX, double camY, double camZ) {
        int qx = clampInt(Math.floor(toLevelX(camX)));
        int qy = clampInt(Math.floor(toLevelY(camY)));
        int qz = clampInt(Math.floor(toLevelZ(camZ)));
        return new Camera(qx, qy, qz, (float) (toWorldX(qx) - camX), (float) (toWorldY(qy) - camY), (float) (toWorldZ(qz) - camZ));
    }

    /** World position of a level cell's centre (where composed light and tints are sampled, 14.3). */
    public double[] cellCentre(int x, int y, int z) {
        return new double[]{toWorldX(x + 0.5D), toWorldY(y + 0.5D), toWorldZ(z + 0.5D)};
    }

    private static int clampInt(double v) {
        return (int) Math.max(Integer.MIN_VALUE / 2, Math.min(Integer.MAX_VALUE / 2, v));
    }
}
