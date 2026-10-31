package gulliverblocks.frame;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The Entity Window (DESIGN.md 7.3): while a body is in frame k, entity
 * queries made in lattice k's level see the world's entities. The box is
 * mapped to world coordinates, the world's entity sections are queried and
 * the results filtered by their world boxes; the framed body itself (whose
 * fields hold frame values) is matched by its frame box. Outside a frame a
 * lattice level holds no entities (D4) and its queries stay empty.
 */
public final class EntityWindow {
    private EntityWindow() {}

    public static List<Entity> entities(LatticeLevel l, @Nullable Entity except, AABB box, Predicate<? super Entity> selector) {
        Entity framed = ScaleFrame.framedIn(l);
        if (framed == null) return new ArrayList<>();
        List<Entity> out = l.parent().getEntities(except, toWorld(l, box), e -> e != framed && selector.test(e));
        if (framed != except && framed.getBoundingBox().intersects(box) && selector.test(framed)) out.add(framed);
        return out;
    }

    public static <T extends Entity> void entities(LatticeLevel l, EntityTypeTest<Entity, T> type, AABB box, Predicate<? super T> selector,
                                                   List<? super T> output, int maxResults) {
        Entity framed = ScaleFrame.framedIn(l);
        if (framed == null) return;
        l.parent().getEntities(type, toWorld(l, box), e -> e != framed && selector.test(e), output, maxResults);
        if (output.size() >= maxResults) return;
        T self = type.tryCast(framed);
        if (self != null && framed.getBoundingBox().intersects(box) && selector.test(self)) output.add(self);
    }

    /** Collision boxes of the world's entities, in frame coordinates. */
    public static List<VoxelShape> collisions(LatticeLevel l, @Nullable Entity source, AABB area) {
        if (area.getSize() < 1.0E-7) return List.of();
        Entity framed = ScaleFrame.framedIn(l);
        if (framed == null) return List.of();
        Predicate<Entity> canCollide = source == null ? EntitySelector.CAN_BE_COLLIDED_WITH : EntitySelector.NO_SPECTATORS.and(source::canCollideWith);
        List<Entity> found = entities(l, source, area.inflate(1.0E-7), canCollide);
        if (found.isEmpty()) return List.of();
        List<VoxelShape> shapes = new ArrayList<>(found.size());
        for (Entity e : found) shapes.add(Shapes.create(e == framed ? e.getBoundingBox() : toFrame(l, e.getBoundingBox())));
        return shapes;
    }

    public static AABB toWorld(LatticeLevel l, AABB b) {
        return new AABB(ScaleFrame.toWorldX(l, b.minX), ScaleFrame.toWorldY(l, b.minY), ScaleFrame.toWorldZ(l, b.minZ),
                ScaleFrame.toWorldX(l, b.maxX), ScaleFrame.toWorldY(l, b.maxY), ScaleFrame.toWorldZ(l, b.maxZ));
    }

    public static AABB toFrame(LatticeLevel l, AABB b) {
        return new AABB(ScaleFrame.toFrameX(l, b.minX), ScaleFrame.toFrameY(l, b.minY), ScaleFrame.toFrameZ(l, b.minZ),
                ScaleFrame.toFrameX(l, b.maxX), ScaleFrame.toFrameY(l, b.maxY), ScaleFrame.toFrameZ(l, b.maxZ));
    }
}
