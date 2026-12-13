package gulliverblocks.mixin.client;

import gulliverblocks.client.ItemCheck;
import net.minecraft.client.Camera;
//#if MC >= 26.1
import net.minecraft.client.DeltaTracker;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The item check's side camera for the fishing line pictures (round 12, R12-fishline.md): a third-person camera
 * placed beside the player instead of behind it. Does nothing outside the item check. 26.x aligns the
 * camera with its entity in {@code update}, the older versions place it in {@code setup}.
 */
@Mixin(Camera.class)
public abstract class MixinCameraItemCheckR12F {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    //#if MC >= 26.1
    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void gb$r12fSideCamera(DeltaTracker deltaTracker, CallbackInfo ci) {
    //#elif MC >= 1.21.11
    //$$ @Inject(method = "setup", at = @At("TAIL"))
    //$$ private void gb$r12fSideCamera(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, boolean detached, boolean mirrored,
    //$$                                 float partialTick, CallbackInfo ci) {
    //#else
    //$$ @Inject(method = "setup", at = @At("TAIL"))
    //$$ private void gb$r12fSideCamera(net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity entity, boolean detached, boolean mirrored,
    //$$                                 float partialTick, CallbackInfo ci) {
    //#endif
        double[] c = ItemCheck.ENABLED ? ItemCheck.camera : null;
        if (c == null) return;
        setPosition(c[0], c[1], c[2]);
        setRotation((float) c[3], (float) c[4]);
    }
}
