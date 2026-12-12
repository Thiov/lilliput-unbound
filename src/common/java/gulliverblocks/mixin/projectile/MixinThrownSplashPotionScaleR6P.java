//#if MC >= 1.21.2
package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A splash potion's effects at its scale (round 6, D346): vanilla's reach of 4 blocks (2 up and down) and its
 * fall-off with distance in the potion's units, so a 1/8 potion splashes a 1/2-block circle at full strength in
 * the middle.
 */
@Mixin(ThrownSplashPotion.class)
public abstract class MixinThrownSplashPotionScaleR6P {
    @ModifyConstant(method = "onHitAsPotion", constant = {@Constant(doubleValue = 4.0D), @Constant(doubleValue = 2.0D)})
    private double gb$r6pReach(double d) {
        int k = ProjectileScale.lattice((ThrownSplashPotion) (Object) this);
        return k == 0 ? d : d * ProjectileScale.size(k);
    }

    @ModifyConstant(method = "onHitAsPotion", constant = @Constant(doubleValue = 16.0D))
    private double gb$r6pReachSq(double d) {
        int k = ProjectileScale.lattice((ThrownSplashPotion) (Object) this);
        return k == 0 ? d : d * ProjectileScale.size(2 * k);
    }
}
//#endif
