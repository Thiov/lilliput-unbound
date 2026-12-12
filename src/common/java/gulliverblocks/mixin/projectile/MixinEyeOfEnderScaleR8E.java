//#if MC >= 1.21.2
package gulliverblocks.mixin.projectile;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An eye of ender of a scaled item flies vanilla's flight in its own units (round 8, D391): it heads for the
 * stronghold at most 12 of its blocks away and 8 up, and its speeds are its units' (the flight is in world units,
 * every length x 2^k, which is exactly the flight in its frame: the eye collides with nothing). Its item, drawn at
 * its scale (D260), drops where it ends as it was.
 */
@Mixin(EyeOfEnder.class)
public abstract class MixinEyeOfEnderScaleR8E {
    @Shadow
    private Vec3 target;

    @Unique
    private double gb$r8eSize() {
        EyeOfEnder self = (EyeOfEnder) (Object) this;
        if (self.level().isClientSide()) return 1.0D;
        int k = ItemScale.of(self.getItem());
        return k == 0 ? 1.0D : Math.scalb(1.0D, k);
    }

    @Inject(method = "signalTo", at = @At("RETURN"))
    private void gb$r8eSignal(Vec3 to, CallbackInfo ci) {
        double s = gb$r8eSize();
        if (s == 1.0D) return;
        EyeOfEnder self = (EyeOfEnder) (Object) this;
        Vec3 d = to.subtract(self.position());
        double h = d.horizontalDistance();
        target = h > 12.0D * s ? self.position().add(d.x / h * 12.0D * s, 8.0D * s, d.z / h * 12.0D * s) : to;
    }

    @ModifyArg(method = "tick", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;updateDeltaMovement(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gb$r8eOld(Vec3 v) {
        double s = gb$r8eSize();
        return s == 1.0D ? v : v.scale(1.0D / s);
    }

    @ModifyArg(method = "tick", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;updateDeltaMovement(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gb$r8ePos(Vec3 v) {
        double s = gb$r8eSize();
        return s == 1.0D ? v : v.scale(1.0D / s);
    }

    @ModifyArg(method = "tick", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;updateDeltaMovement(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gb$r8eTarget(Vec3 v) {
        double s = gb$r8eSize();
        return s == 1.0D ? v : v.scale(1.0D / s);
    }

    @ModifyArg(method = "tick", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private Vec3 gb$r8eSpeed(Vec3 v) {
        double s = gb$r8eSize();
        return s == 1.0D ? v : v.scale(s);
    }
}
//#endif
