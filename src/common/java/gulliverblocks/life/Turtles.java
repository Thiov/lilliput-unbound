package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.TurtleInvokerR13L;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.phys.Vec3;

/**
 * A turtle's beach at its size (round 13, D516). Its home is a world block, as vanilla saves it; the distances it
 * measures to it (near enough to lay 9, gone home 7, slow near home 16, far away 64) count in its own blocks. The laying
 * goal itself runs in its frame ({@link BlockGoals}): it finds sand of its lattice or coarser sand seen through the view,
 * and lays eggs of its lattice on it.
 */
public final class Turtles {
    private Turtles() {}

    private static double scale(Turtle turtle) {
        double s = Bodies.size(turtle);
        return s > 0.0D && Double.isFinite(s) ? s : 1.0D;
    }

    /** Vanilla's {@code home.closerToCenterThan(position, d)}, with d in the turtle's blocks and its position read in the world. */
    public static boolean near(Turtle turtle, BlockPos home, Position at, double d) {
        Vec3 p = new Vec3(at.x(), at.y(), at.z());
        if (turtle.level() instanceof LatticeLevel l) p = Exporter.toWorld(l, p.x, p.y, p.z);
        return home.closerToCenterThan(p, d * scale(turtle));
    }

    /**
     * A smaller turtle's last stretch home: vanilla's random steps "towards home" are up to 16 world blocks long, 128 of
     * a 1/8 turtle's, and would overshoot its beach for ever; within 16 blocks it walks straight there, and once it is
     * home (7 of its blocks) it takes none of those steps any more: they would carry it off while it lays.
     */
    public static boolean straightHome(Turtle turtle, double speed) {
        if (scale(turtle) >= 1.0D || !(turtle.level() instanceof ServerLevel world) || !FrameBehaviors.framedBody(world, turtle)) return false;
        BlockPos home = ((TurtleInvokerR13L) turtle).gb$r13lHome();
        if (near(turtle, home, turtle.position(), 7.0D)) return true;
        if (!turtle.getNavigation().isDone()) return false;
        if (!home.closerToCenterThan(turtle.position(), 16.0D)) return false;
        return turtle.getNavigation().moveTo(home.getX() + 0.5D, home.getY(), home.getZ() + 0.5D, speed);
    }

    /** A turtle leaving a lattice level (hatched from an egg there): its home, a block of that level, becomes the world's. */
    public static void exported(Turtle turtle, LatticeLevel from) {
        BlockPos home = ((TurtleInvokerR13L) turtle).gb$r13lHome();
        turtle.setHomePos(BlockPos.ZERO.equals(home) ? turtle.blockPosition()
                : BlockPos.containing(Exporter.toWorld(from, home.getX() + 0.5D, home.getY() + 0.5D, home.getZ() + 0.5D)));
    }
}
