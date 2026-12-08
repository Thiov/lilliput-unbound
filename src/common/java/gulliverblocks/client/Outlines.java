package gulliverblocks.client;

import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Lattice outlines as vanilla outlines (DESIGN.md 9.1): a block's shape in
 * its lattice becomes a shape in world units relative to a world block
 * position, which vanilla's outline drawing takes as it is (lines of
 * vanilla's width and colour, at the block's size). The arithmetic is
 * unit-tested ({@link #relative}, {@link #cell}).
 */
public final class Outlines {
    private Outlines() {}

    /** A shape in world units relative to {@code base}. */
    public record Placed(BlockPos base, VoxelShape shape) {
    }

    /** Whether tile-local coordinates are inside a fine lattice's tile (not in a seam band). */
    public static boolean inTile(long x, long z) {
        long half = 1L << (LatticeTransform.TILE_BITS - 1);
        return x >= -half && x < half && z >= -half && z < half;
    }

    /** The absolute cell of a level position (the inverse of the client transform's anchor). */
    public static Cell cell(LatticeTransform t, int x, int y, int z) {
        return new Cell(t.lattice(), (int) (x + (long) t.ax()), (int) (y + (long) t.ay()), (int) (z + (long) t.az()));
    }

    /** The world block position a placed shape is relative to: the block holding its lowest corner. */
    public static int base(double origin, double min, double scale) {
        return (int) Math.floor(origin + min * scale);
    }

    /** A coordinate of the lattice shape (0..1 in its cell) in world units relative to the base block. */
    public static double relative(double origin, double v, double scale, int base) {
        return (origin - base) + v * scale;
    }

    /**
     * {@code shape} (in the units of its cell) at {@code scale}, with the
     * cell's lowest corner at the world point (ox, oy, oz).
     */
    public static @Nullable Placed place(VoxelShape shape, double scale, double ox, double oy, double oz) {
        if (shape.isEmpty()) return null;
        int bx = base(ox, shape.min(net.minecraft.core.Direction.Axis.X), scale);
        int by = base(oy, shape.min(net.minecraft.core.Direction.Axis.Y), scale);
        int bz = base(oz, shape.min(net.minecraft.core.Direction.Axis.Z), scale);
        VoxelShape[] out = {Shapes.empty()};
        shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> out[0] = Shapes.joinUnoptimized(out[0], Shapes.create(
                relative(ox, x1, scale, bx), relative(oy, y1, scale, by), relative(oz, z1, scale, bz),
                relative(ox, x2, scale, bx), relative(oy, y2, scale, by), relative(oz, z2, scale, bz)), BooleanOp.OR));
        return new Placed(new BlockPos(bx, by, bz), out[0]);
    }

    /** The whole cube of a cell. */
    public static @Nullable Placed cube(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return place(Shapes.block(), s, c.x() * s, c.y() * s, c.z() * s);
    }
}
