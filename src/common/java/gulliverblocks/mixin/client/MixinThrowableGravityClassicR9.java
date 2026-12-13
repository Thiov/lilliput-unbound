//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.entity.projectile.ThrowableProjectile;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinProjectileGravityR9} for thrown things before 1.20.5, the only projectiles with a gravity method of their own. */
//$$ @Mixin(ThrowableProjectile.class)
//$$ public abstract class MixinThrowableGravityClassicR9 {
//$$     @Shadow
//$$     protected abstract float getGravity();
//$$
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/ThrowableProjectile;getGravity()F"))
//$$     private float gb$r9ScaledGravity(ThrowableProjectile self) {
//$$         float g = getGravity();
//$$         int k = g != 0.0F && self.level().isClientSide() ? ClientProjectiles.lattice((Projectile) self) : 0;
//$$         return k == 0 ? g : Math.scalb(g, k);
//$$     }
//$$ }
//#endif
