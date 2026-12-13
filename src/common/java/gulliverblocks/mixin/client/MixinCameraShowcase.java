//#if MC >= 26.1
package gulliverblocks.mixin.client;

import gulliverblocks.client.ShowcaseTour;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The showcase tour's free camera (ShowcaseTour, docs/status/R9-showcase.md): after vanilla (and Gulliver) placed
 * the camera on its entity, the tour's shot replaces position and rotation, and its field of view. Does nothing
 * unless {@code -Dlilliput_unbound.showcase=true} and a shot is set.
 */
@Mixin(Camera.class)
public abstract class MixinCameraShowcase {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void gb$showcaseShot(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!ShowcaseTour.ENABLED) return;
        ShowcaseTour.Shot s = ShowcaseTour.shot(deltaTracker.getGameTimeDeltaPartialTick(true));
        if (s == null) return;
        if (!s.rotationOnly()) setPosition(s.x(), s.y(), s.z());
        setRotation(s.yaw(), s.pitch());
    }

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void gb$showcaseFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        if (ShowcaseTour.ENABLED && ShowcaseTour.fov > 0.0F) cir.setReturnValue(ShowcaseTour.fov);
    }
}
//#endif
