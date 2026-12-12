//#if MC >= 1.21.2
package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A lingering potion's cloud at its scale (round 6, D346): vanilla's radius 3, shrinking by 0.5 per use and to
 * nothing over its 600 ticks, in the potion's units. The cloud is marked with its lattice so that it lives as long
 * as vanilla's does (its minimum radius and height are scaled too, MixinAreaEffectCloudScaleR6P).
 */
@Mixin(ThrownLingeringPotion.class)
public abstract class MixinThrownLingeringPotionScaleR6P {
    @Redirect(method = "onHitAsPotion", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/AreaEffectCloud;setRadius(F)V"))
    private void gb$r6pCloudRadius(AreaEffectCloud cloud, float radius) {
        int k = ProjectileScale.lattice((ThrownLingeringPotion) (Object) this);
        if (k != 0) {
            cloud.addTag(ProjectileScale.CLOUD + k);
            radius *= (float) ProjectileScale.size(k);
        }
        cloud.setRadius(radius);
    }

    @ModifyConstant(method = "onHitAsPotion", constant = @Constant(floatValue = -0.5F))
    private float gb$r6pCloudShrink(float onUse) {
        int k = ProjectileScale.lattice((ThrownLingeringPotion) (Object) this);
        return k == 0 ? onUse : onUse * (float) ProjectileScale.size(k);
    }
}
//#endif
