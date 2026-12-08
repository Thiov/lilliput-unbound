package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.FrameBehaviors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The POI bridge for class behaviours (P7, D135): working at a job site,
 * going to a potential one, sleeping in a bed and walking to a target of a
 * lattice run in the mob's frame, with the lattice level as their level
 * (see {@link FrameBehaviors}). The call is repeated inside the frame; there
 * the body's level is the lattice level, which lets it through.
 */
@Mixin(Behavior.class)
public abstract class MixinBehaviorP7 {
    @Shadow
    public abstract boolean tryStart(ServerLevel level, LivingEntity body, long timestamp);

    @Shadow
    public abstract void tickOrStop(ServerLevel level, LivingEntity body, long timestamp);

    @Shadow
    public abstract void doStop(ServerLevel level, LivingEntity body, long timestamp);

    @Inject(method = "tryStart", at = @At("HEAD"), cancellable = true)
    private void gb$p7bStartInFrame(ServerLevel level, LivingEntity body, long timestamp, CallbackInfoReturnable<Boolean> cir) {
        if (!FrameBehaviors.wants((Behavior<?>) (Object) this, level, body)) return;
        LatticeLevel l = FrameBehaviors.enter(body);
        if (l == null) return;
        LatticeLevel before = FrameBehaviors.swap(l);
        try {
            cir.setReturnValue(tryStart(l, body, timestamp));
        } finally {
            FrameBehaviors.swap(before);
            gulliverblocks.frame.ScaleFrame.exit(body);
        }
    }

    @Inject(method = "tickOrStop", at = @At("HEAD"), cancellable = true)
    private void gb$p7bTickInFrame(ServerLevel level, LivingEntity body, long timestamp, CallbackInfo ci) {
        if (!FrameBehaviors.wants((Behavior<?>) (Object) this, level, body)) return;
        LatticeLevel l = FrameBehaviors.enter(body);
        if (l == null) return;
        LatticeLevel before = FrameBehaviors.swap(l);
        try {
            tickOrStop(l, body, timestamp);
            ci.cancel();
        } finally {
            FrameBehaviors.swap(before);
            gulliverblocks.frame.ScaleFrame.exit(body);
        }
    }

    @Inject(method = "doStop", at = @At("HEAD"), cancellable = true)
    private void gb$p7bStopInFrame(ServerLevel level, LivingEntity body, long timestamp, CallbackInfo ci) {
        if (!FrameBehaviors.wants((Behavior<?>) (Object) this, level, body)) return;
        LatticeLevel l = FrameBehaviors.enter(body);
        if (l == null) return;
        LatticeLevel before = FrameBehaviors.swap(l);
        try {
            doStop(l, body, timestamp);
            ci.cancel();
        } finally {
            FrameBehaviors.swap(before);
            gulliverblocks.frame.ScaleFrame.exit(body);
        }
    }
}
