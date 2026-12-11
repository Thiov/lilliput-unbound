package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A thrown potion's splash at its scale (round 6, D346): vanilla's 4-block reach (2 up and down) in the potion's
 * units for water's work (extinguishing, hurting water-sensitive bodies, rehydrating axolotls); the effects'
 * reach is MixinThrownSplashPotionScaleR6P's. The landing runs in the world (D140), so the distances are world
 * units scaled by 2^k.
 */
@Mixin(AbstractThrownPotion.class)
public abstract class MixinThrownPotionScaleR6P {
    @ModifyConstant(method = "affectEntitiesAround", constant = {@Constant(doubleValue = 4.0D), @Constant(doubleValue = 2.0D)})
    private double gb$r6pReach(double d) {
        int k = ProjectileScale.lattice((AbstractThrownPotion) (Object) this);
        return k == 0 ? d : d * ProjectileScale.size(k);
    }

    @ModifyConstant(method = "affectEntitiesAround", constant = @Constant(doubleValue = 16.0D))
    private double gb$r6pReachSq(double d) {
        int k = ProjectileScale.lattice((AbstractThrownPotion) (Object) this);
        return k == 0 ? d : d * ProjectileScale.size(2 * k);
    }
}
