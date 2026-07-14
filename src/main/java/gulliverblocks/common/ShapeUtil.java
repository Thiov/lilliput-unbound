package gulliverblocks.common;

import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** VoxelShape scaling/translation helpers (there is no vanilla transform API). */
public final class ShapeUtil {
    private ShapeUtil() {}

    /**
     * Scale a shape about the origin and translate it, optionally clipping
     * to the unit cell. Coordinates are in block units.
     */
    public static VoxelShape scaleTranslate(VoxelShape shape, double scale,
                                            double dx, double dy, double dz,
                                            boolean clipToUnit) {
        if (shape.isEmpty()) return shape;
        VoxelShape out = Shapes.empty();
        List<AABB> boxes = shape.toAabbs();
        for (AABB b : boxes) {
            double x0 = b.minX * scale + dx, y0 = b.minY * scale + dy, z0 = b.minZ * scale + dz;
            double x1 = b.maxX * scale + dx, y1 = b.maxY * scale + dy, z1 = b.maxZ * scale + dz;
            if (clipToUnit) {
                x0 = Math.max(0.0, x0); y0 = Math.max(0.0, y0); z0 = Math.max(0.0, z0);
                x1 = Math.min(1.0, x1); y1 = Math.min(1.0, y1); z1 = Math.min(1.0, z1);
                if (x1 - x0 < 1.0E-7 || y1 - y0 < 1.0E-7 || z1 - z0 < 1.0E-7) continue;
            }
            out = Shapes.or(out, Shapes.box(x0, y0, z0, x1, y1, z1));
        }
        return out;
    }
}
