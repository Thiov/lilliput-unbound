package gulliverblocks.mixin;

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
 * reads world blocks at node coordinates).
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
        if (targets.isEmpty() || !FramePaths.framed(mob)) return;
        FramePaths.FramedPath fp = FramePaths.find(mob, Vec3.atBottomCenterOf(targets.iterator().next()), reachRange, maxPathLength);
        gb$follower = fp == null ? null : new FramePaths.Follower(fp);
        cir.setReturnValue(fp == null ? null : fp.path());
    }

    @Unique
    private FramePaths.@Nullable Follower gb$framedFollower() {
        FramePaths.Follower f = gb$follower;
        return f != null && path != null && path == f.path().path() ? f : null;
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
        if (gb$framedFollower() != null) ci.cancel();
    }
}
