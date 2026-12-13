//#if MC >= 26.3
package gulliverblocks.mixin.client;

import gulliverblocks.client.GalleryShots;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The store-page pictures' free camera (GalleryShots, docs/status/R12-gallery.md): after vanilla (and Gulliver)
 * placed the camera on its entity, the plan's camera replaces position and rotation, and its field of view. Does
 * nothing unless {@code -Dlilliput_unbound.gallery} is set and the plan set a camera.
 */
@Mixin(Camera.class)
public abstract class MixinCameraGallery {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void gb$galleryShot(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!GalleryShots.ENABLED) return;
        GalleryShots.Shot s = GalleryShots.shot(deltaTracker.getGameTimeDeltaPartialTick(true));
        if (s == null) return;
        setPosition(s.x(), s.y(), s.z());
        setRotation(s.yaw(), s.pitch());
    }

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void gb$galleryFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        if (GalleryShots.ENABLED && GalleryShots.fov > 0.0F) cir.setReturnValue(GalleryShots.fov);
    }
}
//#endif
