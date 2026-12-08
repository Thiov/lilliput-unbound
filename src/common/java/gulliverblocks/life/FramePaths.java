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

    /** A vanilla path that is a frame path carries its {@link FramedPath} (MixinPathP7). */
    public interface Framed {
        @Nullable FramedPath gb$p7bFramed();

        void gb$p7bSetFramed(FramedPath path);
    }

    /** The frame path behind a vanilla path, or null for a path in world coordinates. */
    public static @Nullable FramedPath of(@Nullable Path path) {
        return path == null ? null : ((Framed) (Object) path).gb$p7bFramed();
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
            out[0] = search(mob, l, Set.of(BlockPos.containing(ScaleFrame.toFrame(l, worldTarget))), reachRange, (float) (worldLength / l.scale()));
        });
        return out[0];
    }

    /**
     * Finds a path for a mob that is in its frame right now (the POI bridge:
     * brain behaviours running in the frame) to targets given in frame
     * coordinates; {@code frameLength} is in frame blocks. Null when the mob
     * isn't framed or no path starts.
     */
    public static @Nullable FramedPath findInFrame(Mob mob, Set<BlockPos> frameTargets, int reachRange, float frameLength) {
        if (!(mob.level() instanceof LatticeLevel l) || frameTargets.isEmpty()) return null;
        return search(mob, l, frameTargets, reachRange, frameLength);
    }

    private static @Nullable FramedPath search(Mob mob, LatticeLevel l, Set<BlockPos> targets, int reachRange, float frameLength) {
        float length = Math.min(MAX_FRAME_LENGTH, frameLength);
        BlockPos from = mob.blockPosition();
        int r = (int) length + 8;
        ViewRegion region = new ViewRegion(l, from.offset(-r, -r, -r), from.offset(r, r, r));
        PathFinder finder = new PathFinder(mob.getNavigation().getNodeEvaluator(), Mth.floor(length * 16.0F));
        Path p = finder.findPath(region, mob, targets, length, reachRange, 1.0F);
        if (p == null) return null;
        FramedPath fp = new FramedPath(l, p);
        ((Framed) (Object) p).gb$p7bSetFramed(fp);
        return fp;
    }

    /** The block a mob's AI feels at a position of its frame level: the view, a marker resolved to the real block behind it. */
    public static BlockState surface(LatticeLevel l, BlockPos pos) {
        return l.isOutsideBuildHeight(pos) ? Blocks.AIR.defaultBlockState() : Surfaces.surface(l, pos, l.viewState(pos));
    }

    /**
     * Vanilla's "the block I stand in is in my way, jump" test of
     * {@code MoveControl.tick}, in frame units (D134): the block at the
     * mob's frame position, its collision shape in the lattice's view.
     * Null when the mob has no frame (vanilla's own test applies).
     */
    public static @Nullable Boolean blockedInFrame(Mob mob) {
        Boolean[] out = new Boolean[1];
        ScaleFrame.run(mob, () -> {
            if (!(mob.level() instanceof LatticeLevel l)) return;
            BlockPos pos = mob.blockPosition();
            BlockState view = l.isOutsideBuildHeight(pos) ? Blocks.AIR.defaultBlockState() : l.viewState(pos);
            net.minecraft.world.phys.shapes.VoxelShape shape = view.getCollisionShape(l, pos);
            BlockState real = Surfaces.surface(l, pos, view);
            out[0] = !shape.isEmpty() && mob.getY() < shape.max(net.minecraft.core.Direction.Axis.Y) + pos.getY()
                    && !real.is(net.minecraft.tags.BlockTags.DOORS) && !real.is(net.minecraft.tags.BlockTags.FENCES);
        });
        return out[0];
    }

    /** 2^k of the lattice a framed mob moves in (world blocks per frame block); 1 for a mob without a frame. */
    public static double frameScale(Mob mob) {
        if (!framed(mob)) return 1.0D;
        ScaleFrame.State st = ScaleFrame.state(mob);
        return Math.scalb(1.0D, st != null && st.lattice() != 0 ? st.lattice() : Bodies.latticeFor(Bodies.size(mob)));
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
            this(path, 0);
        }

        /** Follows from node {@code from} on (a path taken over half-way, at least past the start node). */
        public Follower(FramedPath path, int from) {
            this.path = path;
            this.next = Math.min(Math.max(1, from), path.path().getNodeCount());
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
