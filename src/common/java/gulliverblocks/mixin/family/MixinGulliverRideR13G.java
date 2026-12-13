package gulliverblocks.mixin.family;

import gulliverblocks.frame.Matter;
import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Giants in giant boats (D542, owner's play-test of 1.0.0): Gulliver refuses a rider more than twice its vehicle's size,
 * and takes every boat and cart for size 1, so a 4x or 8x player got into no boat at all. For a vehicle of another scale
 * Lilliput's own rule (D438: a vehicle of your size or bigger) decides. Without Gulliver this mixin has no target.
 */
@Pseudo
@Mixin(targets = "gulliver.common.TinyMounts", remap = false)
public abstract class MixinGulliverRideR13G {
    @Inject(method = "tooBigFor", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void gb$r13gScaledVehicle(Entity rider, Entity vehicle, CallbackInfoReturnable<Boolean> cir) {
        if (Matter.lattice(vehicle) != 0) cir.setReturnValue(!Riding.fits(rider, vehicle));
    }
}
