package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.GulliverFrames;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.frame.Surfaces;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Path finding in the mob's frame (DESIGN.md 7.6). A framed mob's path is
 * searched with vanilla's node evaluator over a {@link PathNavigationRegion}
 * that reads lattice k's view (real lattice blocks, covers and split
 * aggregates), with the mob at its frame position and frame dimensions, so a
 * 1/8 zombie paths through 1/8 doorways and around 1/8 walls. The result
 * keeps its nodes in frame (level) coordinates; {@link FramedPath#worldNode}
 * gives the point to walk to in world units (D90, D91).
 */
public final class FramePaths {
    /** Longest search in frame blocks (D92): the world length x 2^-k, capped. */
    public static final float MAX_FRAME_LENGTH = 48.0F;

    private FramePaths() {
    }

    /** A path in lattice k's frame. */
    public record FramedPath(LatticeLevel level, Path path) {
        public boolean canReach() {
            return path.canReach();
        }

        /** Where node i stands, in world units (the node's floor centre). */
        public Vec3 worldNode(int i) {
            Node n = path.getNode(i);
            return ScaleFrame.toWorld(level, new Vec3(n.x + 0.5D, n.y, n.z + 0.5D));
        }
    }

    /**
     * Finds a path for {@code mob} to a world target, searched in the mob's
     * frame; null when the mob has no frame (size 1) or no path starts.
     * {@code worldLength} is the search length in world blocks (vanilla's
     * follow range).
     */
    public static @Nullable FramedPath find(Mob mob, Vec3 worldTarget, int reachRange, float worldLength) {
        FramedPath[] out = new FramedPath[1];
        ScaleFrame.run(mob, () -> {
            if (!(mob.level() instanceof LatticeLevel l)) return;
            float length = Math.min(MAX_FRAME_LENGTH, (float) (worldLength / l.scale()));
            BlockPos from = mob.blockPosition();
            BlockPos target = BlockPos.containing(ScaleFrame.toFrame(l, worldTarget));
            int r = (int) length + 8;
            ViewRegion region = new ViewRegion(l, from.offset(-r, -r, -r), from.offset(r, r, r));
            PathFinder finder = new PathFinder(mob.getNavigation().getNodeEvaluator(), Mth.floor(length * 16.0F));
            Path p = finder.findPath(region, mob, Set.of(target), length, reachRange, 1.0F);
            if (p != null) out[0] = new FramedPath(l, p);
        });
        return out[0];
    }

    /**
     * Whether this mob's paths are searched in a frame: its body moves in a
     * lattice k != 0 (DESIGN.md 7.2, without the hysteresis; a size that
     * the world's enabled lattices clamp to 0 then finds no path).
     */
    public static boolean framed(Mob mob) {
        if (!(mob.level() instanceof ServerLevel) || mob.level() instanceof LatticeLevel) return false;
        double size = Bodies.size(mob);
        if (size == 1.0D || !GulliverFrames.installed() && Bodies.testSize(mob) == null) return false;
        return Bodies.latticeFor(size) != 0;
    }

    /** Self-test diagnostics: what the evaluator sees around a framed mob. */
    public static String probe(Mob mob) {
        StringBuilder sb = new StringBuilder();
        ScaleFrame.run(mob, () -> {
            if (!(mob.level() instanceof LatticeLevel l)) {
                sb.append("not framed");
                return;
            }
            BlockPos p = mob.blockPosition();
            ViewRegion region = new ViewRegion(l, p.offset(-8, -8, -8), p.offset(8, 8, 8));
            net.minecraft.world.level.pathfinder.PathfindingContext c = new net.minecraft.world.level.pathfinder.PathfindingContext(region, mob);
            sb.append("at ").append(p).append(" bb ").append(mob.getBoundingBox()).append(" below ").append(region.getBlockState(p.below()))
                    .append(" here ").append(region.getBlockState(p)).append(" step ").append(mob.maxUpStep()).append(" types");
            for (BlockPos q : new BlockPos[]{p, p.east(), p.west(), p.north(), p.south()})
                sb.append(' ').append(net.minecraft.world.level.pathfinder.WalkNodeEvaluator.getPathTypeStatic(c, q.mutable()));
            sb.append(" free ").append(region.noCollision(mob, mob.getBoundingBox().move(1, 0, 0)));
        });
        return sb.toString();
    }

    /**
     * Follows a frame path in world units (D91): every tick the mob's move
     * control is pointed at the next node's world position; a node counts as
     * reached within vanilla's waypoint distance measured in the frame
     * (half the frame width, at least 0.75 minus it), x 2^k in the world.
     */
    public static final class Follower {
        private final FramedPath path;
        private int next;

        public Follower(FramedPath path) {
            this.path = path;
            this.next = Math.min(1, path.path().getNodeCount());
        }

        public FramedPath path() {
            return path;
        }

        public boolean done() {
            return next >= path.path().getNodeCount();
        }

        public int next() {
            return next;
        }

        /** One tick, before the mob's AI step; false once the path is done. */
        public boolean tick(Mob mob, double speed) {
            double scale = path.level().scale();
            double frameWidth = mob.getBbWidth() / scale;
            double reach = (frameWidth > 0.75D ? frameWidth / 2.0D : 0.75D - frameWidth / 2.0D) * scale;
            while (!done()) {
                Vec3 at = path.worldNode(next);
                double dx = at.x - mob.getX(), dz = at.z - mob.getZ();
                if (dx * dx + dz * dz < reach * reach && Math.abs(at.y - mob.getY()) < scale) next++;
                else break;
            }
            if (done()) {
                Vec3 end = path.worldNode(path.path().getNodeCount() - 1);
                mob.getMoveControl().setWantedPosition(end.x, end.y, end.z, 0.0D);
                return false;
            }
            Vec3 at = path.worldNode(next);
            mob.getMoveControl().setWantedPosition(at.x, at.y, at.z, speed);
            return true;
        }
    }

    /** A path region over lattice k's view; never loads lattice chunks that hold no data. */
    static final class ViewRegion extends PathNavigationRegion {
        private static final BlockState AIR = Blocks.AIR.defaultBlockState();
        private final LatticeLevel lattice;

        ViewRegion(LatticeLevel l, BlockPos start, BlockPos end) {
            super(l, start, end);
            this.lattice = l;
            this.allEmpty = false;
        }

        /** Path types read the real block behind a marker (a cover is its owner, D93). */
        @Override
        public BlockState getBlockState(BlockPos pos) {
            return isOutsideBuildHeight(pos) ? AIR : Surfaces.surface(lattice, pos, lattice.viewState(pos));
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        /** Collisions read the view itself: a cover collides as its slice. */
        @Override
        public BlockGetter getChunkForCollisions(int chunkX, int chunkZ) {
            BlockGetter view = lattice.getChunkForCollisions(chunkX, chunkZ);
            return view != null ? view : this;
        }
    }
}
