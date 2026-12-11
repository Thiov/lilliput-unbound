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

    /** Depth of detection queries (pressure plates, detector rails, tripwires, buttons; D145). */
    private static int detecting;
    /** Depth of pressure plates' counts: they also see heavy enough bodies of other scales (D403). */
    private static int pressing;

    /**
     * Runs a detection query of a block: which bodies rest on a pressure
     * plate, a detector rail, in a tripwire, in a button (D145). In a
     * lattice level it sees the bodies of that lattice (those whose Scale
     * Frame is this lattice), by their world boxes, also when no body is
     * framed: the block's scheduled re-check runs outside any frame and
     * must still find the body that pressed it.
     */
    public static <T> T detect(java.util.function.Supplier<T> query) {
        detecting++;
        try {
            return query.get();
        } finally {
            detecting--;
        }
    }

    /**
     * A pressure plate's count (D403): as {@link #detect}, plus the bodies of
     * any other scale whose world box touches the plate and that are heavy
     * enough for it (Contact's plate weight, Gulliver's tiny size relative to
     * the plate). The press and the plate's re-check count alike.
     */
    public static <T> T detectPlate(java.util.function.Supplier<T> query) {
        pressing++;
        try {
            return detect(query);
        } finally {
            pressing--;
        }
    }

    /** A detection query's bodies: of this lattice (D145); for a plate, any body heavy enough for it, its own lattice's too (D403). */
    private static boolean detected(LatticeLevel l, Entity e) {
        return pressing > 0 ? gulliverblocks.family.Contact.presses(l.lattice(), e) : ofLattice(l, e);
    }

    /** The framed body itself, for a plate: only when heavy enough (a 1/64 body is framed in the finest lattice, D403). */
    private static boolean framedCounts(LatticeLevel l, Entity framed) {
        return pressing == 0 || gulliverblocks.family.Contact.presses(l.lattice(), framed);
    }

    /** Whether a body belongs to this lattice: its frame is (or was, when it last moved) in it. */
    private static boolean ofLattice(LatticeLevel l, Entity e) {
        ScaleFrame.State s = ScaleFrame.state(e);
        return s != null && s.lattice() == l.lattice();
    }

    /**
     * A world entity's box as code running in a frame must see it: mapped
     * into the frame of the body framed right now (hit tests of a framed
     * projectile, D140). The framed body's own box already is a frame box.
     */
    public static AABB frameBox(Entity e) {
        Entity framed = ScaleFrame.framedBody();
        if (framed == null || framed == e || !(framed.level() instanceof LatticeLevel l) || e.level() == l) return e.getBoundingBox();
        return toFrame(l, e.getBoundingBox());
    }

    /** A world entity's position as code running in a frame must see it (see {@link #frameBox}). */
    public static net.minecraft.world.phys.Vec3 framePosition(Entity e) {
        Entity framed = ScaleFrame.framedBody();
        if (framed == null || framed == e || !(framed.level() instanceof LatticeLevel l) || e.level() == l) return e.position();
        return ScaleFrame.toFrame(l, e.position());
    }

    public static List<Entity> entities(LatticeLevel l, @Nullable Entity except, AABB box, Predicate<? super Entity> selector) {
        Entity framed = ScaleFrame.framedIn(l);
        // an explosion's pass through this lattice hits blocks only: entities are hit once, in the world (P5; D142)
        if (gulliverblocks.matter.Explosions.inPass()) return new ArrayList<>();
        // a block of this lattice looking for bodies (beacon, conduit, bell, hopper, dispenser; D352)
        Predicate<Entity> sight = gulliverblocks.family.Sight.rule(l);
        if (sight != null) return gulliverblocks.family.Sight.entities(l, sight, except, box, selector);
        if (detecting > 0) {
            List<Entity> out = l.parent().getEntities(except, toWorld(l, box), e -> e != framed && detected(l, e) && selector.test(e));
            if (framed != null && framed != except && framed.getBoundingBox().intersects(box) && selector.test(framed) && framedCounts(l, framed)) out.add(framed);
            return out;
        }
        if (framed == null) return new ArrayList<>();
        List<Entity> out = l.parent().getEntities(except, toWorld(l, box), e -> e != framed && selector.test(e));
        if (framed != except && framed.getBoundingBox().intersects(box) && selector.test(framed)) out.add(framed);
        return out;
    }

    public static <T extends Entity> void entities(LatticeLevel l, EntityTypeTest<Entity, T> type, AABB box, Predicate<? super T> selector,
                                                   List<? super T> output, int maxResults) {
        Entity framed = ScaleFrame.framedIn(l);
        if (gulliverblocks.matter.Explosions.inPass()) return;
        Predicate<Entity> sight = gulliverblocks.family.Sight.rule(l);
        if (sight != null) {
            gulliverblocks.family.Sight.entities(l, sight, type, box, selector, output, maxResults);
            return;
        }
        boolean detect = detecting > 0;
        if (framed == null && !detect) return;
        l.parent().getEntities(type, toWorld(l, box), e -> e != framed && (!detect || detected(l, e)) && selector.test(e), output, maxResults);
        if (framed == null) return;
        if (output.size() >= maxResults) return;
        T self = type.tryCast(framed);
        if (self != null && framed.getBoundingBox().intersects(box) && selector.test(self) && (!detect || framedCounts(l, framed))) output.add(self);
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
