//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.version.classic.Landing;
//$$ import net.minecraft.world.entity.projectile.ThrowableProjectile;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.phys.HitResult;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** What a framed projectile does where it lands is done in the world ({@code MixinProjectileFrame}, see {@link Landing}). */
//$$ @Mixin(ThrowableProjectile.class)
//$$ public abstract class MixinThrowableLandClassic extends Projectile {
//$$     private MixinThrowableLandClassic() {
//$$         super(null, null);
//$$     }
//$$
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/projectile/ThrowableProjectile;onHit(Lnet/minecraft/world/phys/HitResult;)V"))
//$$     private void gb$p3cLandInWorld(ThrowableProjectile self, HitResult hit) {
//$$         Landing.land(self, hit, this::onHit);
//$$     }
//$$ }
//#endif
