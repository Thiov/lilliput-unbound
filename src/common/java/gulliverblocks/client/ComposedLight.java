package gulliverblocks.client;

/**
 * Client light composition (DESIGN.md 14.3, D38): the light a lattice cell
 * is drawn with is the brightest block light any scale computed there and
 * the darkest sky light (a roof at any scale shades it). The world (lattice
 * 0) always takes part; the lattice level's own light is its engine's.
 */
public final class ComposedLight {
    private ComposedLight() {}

    public static int block(int lattice, int world) {
        return Math.max(lattice, world);
    }

    public static int sky(int lattice, int world) {
        return Math.min(lattice, world);
    }
}
