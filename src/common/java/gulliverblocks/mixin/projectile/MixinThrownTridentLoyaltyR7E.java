package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** A scaled loyal trident returns at its own frame's speed (round 7, D378): the pull per loyalty level x 2^k in world units. */
@Mixin(ThrownTrident.class)
public abstract class MixinThrownTridentLoyaltyR7E {
    @ModifyConstant(method = "tick", constant = @Constant(doubleValue = 0.05D))
    private double gb$r7eLoyaltyPull(double pull) {
        return ProjectileScale.loyaltyPull((ThrownTrident) (Object) this, pull);
    }
}
