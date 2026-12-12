package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The knockback of a hit by a scaled projectile is scaled by Gulliver's rule with the projectile in the attacker's
 * place (round 7, D378): a 1/8 arrow pushes a normal body by 1/8 of vanilla, a 1/8 body like vanilla.
 */
@Mixin(LivingEntity.class)
public abstract class MixinProjectileKnockbackR7E {
    //#if MC >= 26.2
    @ModifyVariable(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double gb$r7eProjectileKnockback(double power, double power2, double xd, double zd, DamageSource source) {
        double f = ProjectileScale.knockbackFactor((LivingEntity) (Object) this, source);
        return f == 1.0D ? power : power * f;
    }
    //#elif MC >= 1.21.2
    //$$ /** Before 26.2 the knockback doesn't know its damage source: the hit's own knockback call, with the hit's source (D415). */
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "hurtServer", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    //$$ private void gb$r7eProjectileKnockback(LivingEntity self, double power, double xd, double zd,
    //$$                                        net.minecraft.server.level.ServerLevel level, DamageSource source, float damage) {
    //$$     double f = ProjectileScale.knockbackFactor(self, source);
    //$$     self.knockback(f == 1.0D ? power : power * f, xd, zd);
    //$$ }
    //#else
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "hurt", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    //$$ private void gb$r7eProjectileKnockback(LivingEntity self, double power, double xd, double zd, DamageSource source, float damage) {
    //$$     double f = ProjectileScale.knockbackFactor(self, source);
    //$$     self.knockback(f == 1.0D ? power : power * f, xd, zd);
    //$$ }
    //#endif
}
