//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.api.ItemScale;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.util.Mth;
//$$ import net.minecraft.world.entity.projectile.EyeOfEnder;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * A scaled eye of ender flies its path at its size (round 8, MixinEyeOfEnderScaleR8E on the newer versions): it rises
//$$  * 8 x s and leads 12 x s blocks, and its steering is vanilla's in units of s. Before 1.21.2 the steering is inline in
//$$  * the tick (no updateDeltaMovement): the new velocity is worked out here the way vanilla 1.21.1 does, in units of s.
//$$  */
//$$ @Mixin(EyeOfEnder.class)
//$$ public abstract class MixinEyeOfEnderScaleClassicR8E {
//$$     @Shadow
//$$     private double tx;
//$$     @Shadow
//$$     private double ty;
//$$     @Shadow
//$$     private double tz;
//$$
//$$     @Unique
//$$     private double gb$r8eSize() {
//$$         EyeOfEnder self = (EyeOfEnder) (Object) this;
//$$         if (self.level().isClientSide()) return 1.0D;
//$$         int k = ItemScale.of(self.getItem());
//$$         return k == 0 ? 1.0D : Math.scalb(1.0D, k);
//$$     }
//$$
//$$     @Inject(method = "signalTo", at = @At("RETURN"))
//$$     private void gb$r8eSignal(BlockPos to, CallbackInfo ci) {
//$$         double s = gb$r8eSize();
//$$         if (s == 1.0D) return;
//$$         EyeOfEnder self = (EyeOfEnder) (Object) this;
//$$         double dx = to.getX() - self.getX(), dz = to.getZ() - self.getZ();
//$$         double h = Math.sqrt(dx * dx + dz * dz);
//$$         if (h > 12.0D * s) {
//$$             tx = self.getX() + dx / h * 12.0D * s;
//$$             tz = self.getZ() + dz / h * 12.0D * s;
//$$             ty = self.getY() + 8.0D * s;
//$$         } else {
//$$             tx = to.getX();
//$$             ty = to.getY();
//$$             tz = to.getZ();
//$$         }
//$$     }
//$$
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
//$$             target = "Lnet/minecraft/world/entity/projectile/EyeOfEnder;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
//$$     private void gb$r8eSteer(EyeOfEnder self, Vec3 vanilla) {
//$$         double s = gb$r8eSize();
//$$         if (s == 1.0D) {
//$$             self.setDeltaMovement(vanilla);
//$$             return;
//$$         }
//$$         Vec3 v = self.getDeltaMovement().scale(1.0D / s);
//$$         double px = (self.getX() + self.getDeltaMovement().x) / s, pz = (self.getZ() + self.getDeltaMovement().z) / s;
//$$         double horizontal = v.horizontalDistance();
//$$         double dx = tx / s - px, dz = tz / s - pz;
//$$         float dist = (float) Math.sqrt(dx * dx + dz * dz);
//$$         float angle = (float) Mth.atan2(dz, dx);
//$$         double speed = Mth.lerp(0.0025D, horizontal, dist);
//$$         double vy = v.y;
//$$         if (dist < 1.0F) {
//$$             speed *= 0.8D;
//$$             vy *= 0.8D;
//$$         }
//$$         int up = self.getY() < ty ? 1 : -1;
//$$         self.setDeltaMovement(new Vec3(Math.cos(angle) * speed, vy + (up - vy) * 0.015F, Math.sin(angle) * speed).scale(s));
//$$     }
//$$ }
//#endif
