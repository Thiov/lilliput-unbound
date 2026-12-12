//#if MC >= 26.1
package gulliverblocks.mixin.client;

import gulliverblocks.client.ItemCheck;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The item check's side camera for the fishing line pictures (round 12, R12-fishline.md): a third-person camera
 * placed beside the player instead of behind it. Does nothing outside the item check. 26.x only (1.21.x places the
 * camera in another method; there the pictures stay behind the player, the numbers don't depend on the camera).
 */
@Mixin(Camera.class)
public abstract class MixinCameraItemCheckR12F {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void gb$r12fSideCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
        double[] c = ItemCheck.ENABLED ? ItemCheck.camera : null;
        if (c == null) return;
        setPosition(c[0], c[1], c[2]);
        setRotation((float) c[3], (float) c[4]);
    }
}
//#endif
