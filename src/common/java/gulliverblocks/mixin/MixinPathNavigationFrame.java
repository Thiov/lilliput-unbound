package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.FramePaths;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * Framed mobs path in their frame (DESIGN.md 7.6, P7 D90/D91): a mob whose
 * body moves in lattice k != 0 gets its path from {@link FramePaths#find}
 * (nodes in frame coordinates), and its navigation follows that path in
 * world units with a {@link FramePaths.Follower} instead of vanilla's
 * {@code followThePath}. {@code trimPath} is skipped for such paths (it
 * reads world blocks at node coordinates). A mob that asks while it is in
 * its frame (the POI bridge, D136) gives its targets in frame coordinates.
 */
@Mixin(PathNavigation.class)
public abstract class MixinPathNavigationFrame {
    @Shadow @Final protected Mob mob;
    @Shadow protected @Nullable Path path;
    @Shadow protected double speedModifier;

    @Unique
    private FramePaths.@Nullable Follower gb$follower;

    @Inject(method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("HEAD"), cancellable = true)
    private void gb$framedCreatePath(Set<BlockPos> targets, int radiusOffset, boolean above, int reachRange, float maxPathLength,
                                     CallbackInfoReturnable<Path> cir) {
        if (targets.isEmpty()) return;
        FramePaths.FramedPath fp;
        if (mob.level() instanceof LatticeLevel)
            // a goal about a block (round 13, D517) wants to stand in the cell it names: vanilla's "within one block" would
            // end the path beside it, where the follower, aiming at cell centres, stays out of the goal's reach
            fp = FramePaths.findInFrame(mob, targets, gulliverblocks.life.BlockGoals.active(mob) != null ? 0 : reachRange, maxPathLength);
        else if (FramePaths.framed(mob)) fp = FramePaths.find(mob, Vec3.atBottomCenterOf(targets.iterator().next()), reachRange, maxPathLength);
        else return;
        cir.setReturnValue(fp == null ? null : fp.path());
    }

    /** The follower of the current path when that is a frame path (whoever handed it to this navigation). */
    @Unique
    private FramePaths.@Nullable Follower gb$framedFollower() {
        FramePaths.FramedPath fp = FramePaths.of(path);
        if (fp == null) return null;
        FramePaths.Follower f = gb$follower;
        if (f == null || f.path() != fp) gb$follower = f = new FramePaths.Follower(fp, path.getNextNodeIndex());
        return f;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void gb$framedTick(CallbackInfo ci) {
        FramePaths.Follower f = gb$framedFollower();
        if (f == null) return;
        ci.cancel();
        if (path.isDone()) return;
        f.tick(mob, speedModifier);
        while (path.getNextNodeIndex() < Math.min(f.next(), path.getNodeCount())) path.advance();
    }

    @Inject(method = "trimPath", at = @At("HEAD"), cancellable = true)
    private void gb$framedTrimPath(CallbackInfo ci) {
        if (FramePaths.of(path) != null) ci.cancel();
    }

    /** Asked in the frame (random walk targets of framed behaviours), the ground is the lattice's view. */
    @Inject(method = "isStableDestination", at = @At("HEAD"), cancellable = true)
    private void gb$p7bStableInFrame(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        //#if MC >= 1.21.2
        if (mob.level() instanceof LatticeLevel l) cir.setReturnValue(FramePaths.surface(l, pos.below()).isSolidRender());
        //#else
        //$$ if (mob.level() instanceof LatticeLevel l) cir.setReturnValue(FramePaths.surface(l, pos.below()).isSolidRender(l, pos.below()));
        //#endif
    }
}
