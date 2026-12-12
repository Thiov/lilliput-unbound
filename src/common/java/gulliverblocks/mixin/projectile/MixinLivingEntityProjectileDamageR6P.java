package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Damage from a projectile of a scale follows Gulliver's size rule for the projectile's size (round 6, D347). */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityProjectileDamageR6P {
    //#if MC >= 1.21.2
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float gb$r6pProjectileSize(float amount, ServerLevel level, DamageSource source) {
    //#else
    //$$ @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    //$$ private float gb$r6pProjectileSize(float amount, DamageSource source) {
    //#endif
        float f = ProjectileScale.damageFactor((LivingEntity) (Object) this, source);
        return f == 1.0F ? amount : amount * f;
    }
}
