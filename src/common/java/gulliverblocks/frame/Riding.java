package gulliverblocks.frame;

import gulliverblocks.api.Bodies;
import net.minecraft.world.entity.Entity;

/**
 * Riding by size (round 12, play-test 8; D438, D439): a body only uses a vehicle of its own size or bigger. "Own size"
 * is the body's own lattice, the window armor fits in (D313): a vehicle fits a rider when the rider is at most
 * 2^(1/2) times the vehicle's size. Sizes are {@link Bodies#size}: a boat's or cart's is its home lattice's (matter,
 * D110), a living mount's its body size (Gulliver's size times a self-test size). A normal player can't board a 1/8
 * boat, a 2x one can't board a normal boat, a 1/8 player boards a normal boat; a boat or cart doesn't pick up a mob
 * too big for it.
 */
public final class Riding {
    private Riding() {}

    /** A rider fits a vehicle up to this many times the vehicle's size: the vehicle is of the rider's own lattice or bigger. */
    public static final double OWN = Math.sqrt(2.0D);
    /** Rounding of continuous sizes (powers of two are exact). */
    private static final double EPS = 1.0E-9D;

    /** Self-test probe: non-forced rides the size rule turned down so far. */
    public static int refused;

    /** Whether {@code rider} may ride {@code vehicle} by size: the vehicle is the rider's own size or bigger. */
    public static boolean fits(Entity rider, Entity vehicle) {
        return fits(Bodies.size(rider), Bodies.size(vehicle));
    }

    /** The rule on sizes alone: rider at most 2^(1/2) x vehicle (unknown or broken sizes never refuse). */
    public static boolean fits(double rider, double vehicle) {
        if (!(rider > 0.0D) || !(vehicle > 0.0D) || !Double.isFinite(rider) || !Double.isFinite(vehicle)) return true;
        return rider <= OWN * vehicle * (1.0D + EPS);
    }

    /**
     * The unit a thing of a lattice touches other bodies in when it is not framed (D440): 2^k for a boat of home
     * lattice k, 1 for everything else. A framed thing already measures in its frame's units; the client frames a
     * boat only while its own player steers it (D380), so an unsteered scaled boat on the client measured its
     * vanilla contact zone (0.2 blocks around its box) in world blocks.
     */
    public static double contactUnit(Entity thing) {
        if (ScaleFrame.activeFrame(thing) != null) return 1.0D;
        int k = Matter.lattice(thing);
        return k == 0 ? 1.0D : Math.scalb(1.0D, k);
    }

    /**
     * A boat's push between itself and a body of another size (D440): vanilla's {@code AbstractBoat.push} and
     * {@code Entity.push(Entity)} at the scale of the smaller of the two (u = the smaller size): the body is pushed only
     * within 0.2 of u's blocks of the boat's box, with vanilla's falloff over u's blocks and 0.05 of u's blocks a tick,
     * each side's share by Gulliver's size rule for pushes on the two sizes (Gulliver counted a boat as size 1, so a 1/8
     * boat shoved a 1/8 player as a normal boat would and couldn't be moved by it). A tiny can walk up to a normal boat
     * as a normal player walks up to a normal boat, and a normal player isn't shoved by a 1/8 boat 0.2 blocks off.
     * Called in world units (outside the boat's frame); false when vanilla's own push is to run (both of size 1).
     */
    public static boolean pushAtScale(Entity boat, Entity other) {
        double sb = Bodies.size(boat), so = Bodies.size(other);
        if (sb == 1.0D && so == 1.0D || !(sb > 0.0D) || !(so > 0.0D)) return false;
        net.minecraft.world.phys.AABB box = boat.getBoundingBox(), ob = other.getBoundingBox();
        if (other instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat) {
            if (!(ob.minY < box.maxY)) return true;
        } else if (!(ob.minY <= box.minY)) {
            return true;
        }
        if (boat.isPassengerOfSameVehicle(other) || other.noPhysics || boat.noPhysics) return true;
        double u = Math.min(sb, so);
        if (!ob.intersects(box.inflate(0.2D * u, 0.0D, 0.2D * u))) return true;
        double dx = (other.getX() - boat.getX()) / u, dz = (other.getZ() - boat.getZ()) / u;
        double far = Math.max(Math.abs(dx), Math.abs(dz));
        if (far < 0.01D) return true;
        far = Math.sqrt(far);
        double f = Math.min(1.0D, 1.0D / far) * 0.05D * u / far;
        dx *= f;
        dz *= f;
        if (!boat.isVehicle() && boat.isPushable()) {
            double share = pushShare(so, sb);
            if (share > 0.0D) boat.push(-dx * share, 0.0D, -dz * share);
        }
        if (!other.isVehicle() && other.isPushable()) {
            double share = pushShare(sb, so);
            if (share > 0.0D) other.push(dx * share, 0.0D, dz * share);
        }
        return true;
    }

    /**
     * A body standing on a scaled boat stays on it when the boat's top rises by a hair (D440). A scaled boat's position
     * reaches its watchers exactly (MixinBoatRidingR12B), so a boat still coming to rest on water raises its box by a
     * millionth of a block now and then; vanilla's collision ignores a box a body's feet are already inside, and a 1/8
     * player standing on a 1/8 boat on 1/8 water fell through it. A scaled boat whose top is above the feet of a moving
     * body by at most a thousandth of the body's size counts with its top at the feet. For a body of another size than 1 a
     * normal boat counts too, up to 0.008 of a block a tick, and the body is carried up with it ({@link #rise}; round 13,
     * D469): a 1/8 player fell through a normal boat as soon as it bobbed up under its feet. Bodies moving in the world only (not framed: frame boxes are another unit), never a boat itself.
     */
    public static java.util.List<net.minecraft.world.phys.shapes.VoxelShape> standOnBoats(Entity body,
            java.util.List<net.minecraft.world.phys.shapes.VoxelShape> shapes) {
        if (shapes.isEmpty() || body instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat || body.level() instanceof FrameSpace) return shapes;
        net.minecraft.world.phys.AABB bb = body.getBoundingBox();
        java.util.List<net.minecraft.world.phys.shapes.VoxelShape> out = null;
        double eps = -1.0D;
        boolean anyBoat = false;
        for (int i = 0; i < shapes.size(); i++) {
            if (shapes.get(i).isEmpty()) continue;
            net.minecraft.world.phys.AABB s = shapes.get(i).bounds();
            double in = s.maxY - bb.minY;
            if (!(in > 0.0D) || in > 0.001D * 8.0D || !(s.minY < bb.minY)) continue;
            if (eps < 0.0D) {
                double size = Bodies.size(body);
                anyBoat = size != 1.0D;
                eps = size == 1.0D ? 0.001D : 0.008D;
            }
            if (in > eps) continue;
            boolean any = anyBoat;
            boolean boat = false;
            for (Entity e : body.level().getEntities(body, s.inflate(1.0E-7D),
                    x -> x instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat && (any || Matter.lattice(x) != 0))) {
                if (e.getBoundingBox().equals(s)) {
                    boat = true;
                    break;
                }
            }
            if (!boat) continue;
            if (out == null) out = new java.util.ArrayList<>(shapes);
            out.set(i, net.minecraft.world.phys.shapes.Shapes.create(new net.minecraft.world.phys.AABB(s.minX, s.minY, s.minZ, s.maxX, bb.minY, s.maxZ)));
        }
        return out == null ? shapes : out;
    }

    /** How far {@link #standOnBoats} found a body's feet under the top of the boat it stands on: what the boat rose by (D469). */
    public static double rise(Entity body, java.util.List<net.minecraft.world.phys.shapes.VoxelShape> shapes,
                              java.util.List<net.minecraft.world.phys.shapes.VoxelShape> stood) {
        double rise = 0.0D;
        if (stood != shapes)
            for (int i = 0; i < shapes.size(); i++)
                if (stood.get(i) != shapes.get(i)) rise = Math.max(rise, shapes.get(i).bounds().maxY - body.getBoundingBox().minY);
        return rise;
    }

    private static java.lang.reflect.@org.jspecify.annotations.Nullable Method gulliverShare;
    private static boolean lookedShare;

    /**
     * How much of vanilla's push a body of size {@code pushed} takes from one of size {@code pusher}: Gulliver's size
     * rule for pushes when Gulliver is installed (a body pushed by one under a quarter its size doesn't move, one
     * pushed by a bigger one moves more), else vanilla's equal shares.
     */
    public static double pushShare(double pusher, double pushed) {
        if (!lookedShare) {
            lookedShare = true;
            try {
                if (gulliverblocks.platform.Services.platform().isModLoaded("gulliver")) {
                    Object cfg = Class.forName("gulliver.common.GulliverConfig").getField("INSTANCE").get(null);
                    Object general = cfg.getClass().getField("general").get(cfg);
                    if (general.getClass().getField("sizePushing").getBoolean(general))
                        gulliverShare = Class.forName("gulliver.common.SizeScaling").getMethod("pushShare", float.class, float.class);
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                gulliverShare = null;
            }
        }
        java.lang.reflect.Method m = gulliverShare;
        if (m == null || pusher == pushed) return 1.0D;
        try {
            return ((Number) m.invoke(null, (float) pusher, (float) pushed)).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 1.0D;
        }
    }
}
