package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ScaledEffects;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A scaled potion's splash particles are drawn at its size and position (round 7, D379): its level events are marked. */
@Mixin(AbstractThrownPotion.class)
public abstract class MixinAbstractThrownPotionEffectsR7E {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void gb$r7eSplashBegin(HitResult hit, CallbackInfo ci) {
        if (!((AbstractThrownPotion) (Object) this).level().isClientSide()) ScaledEffects.splashing((AbstractThrownPotion) (Object) this);
    }

    @Inject(method = "onHit", at = @At("RETURN"))
    private void gb$r7eSplashEnd(HitResult hit, CallbackInfo ci) {
        if (!((AbstractThrownPotion) (Object) this).level().isClientSide()) ScaledEffects.splashing(null);
    }
}
