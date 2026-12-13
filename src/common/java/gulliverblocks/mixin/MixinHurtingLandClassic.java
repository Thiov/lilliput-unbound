//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.version.classic.Landing;
//$$ import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.phys.HitResult;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** What a framed projectile does where it lands is done in the world ({@code MixinProjectileFrame}, see {@link Landing}). */
//$$ @Mixin(AbstractHurtingProjectile.class)
//$$ public abstract class MixinHurtingLandClassic extends Projectile {
//$$     private MixinHurtingLandClassic() {
//$$         super(null, null);
//$$     }
//$$
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/projectile/AbstractHurtingProjectile;onHit(Lnet/minecraft/world/phys/HitResult;)V"))
//$$     private void gb$p3cLandInWorld(AbstractHurtingProjectile self, HitResult hit) {
//$$         Landing.land(self, hit, this::onHit);
//$$     }
//$$ }
//#endif
