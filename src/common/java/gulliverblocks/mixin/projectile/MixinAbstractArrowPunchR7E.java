package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** An arrow's Punch push is scaled like its hit's knockback (round 7, D378): projectile size / target size, within 1/8..8. */
@Mixin(AbstractArrow.class)
public abstract class MixinAbstractArrowPunchR7E {
    @Redirect(method = "doKnockback", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;push(DDD)V"))
    private void gb$r7ePunch(LivingEntity target, double x, double y, double z) {
        double f = ProjectileScale.knockbackFactor(target, (AbstractArrow) (Object) this);
        target.push(x * f, y * f, z * f);
    }
}
