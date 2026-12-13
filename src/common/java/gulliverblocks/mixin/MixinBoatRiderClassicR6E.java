//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.matter.EntityItems;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.vehicle.Boat;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinBoatRiderR6E} before 1.20.5: the boat seats its riders itself, height and fore-aft offset in blocks (D343, D476). */
//$$ @Mixin(Boat.class)
//$$ public abstract class MixinBoatRiderClassicR6E {
//$$     @ModifyArg(method = "positionRider", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;<init>(DDD)V", ordinal = 0), index = 0)
//$$     private double gb$r6eSeatOffset(double offset) {
//$$         int k = EntityItems.home((Entity) (Object) this);
//$$         return k == 0 ? offset : Math.scalb(offset, k);
//$$     }
//$$
//$$     @Inject(method = "getPassengersRidingOffset", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r6eSeatHeight(CallbackInfoReturnable<Double> cir) {
//$$         int k = EntityItems.home((Entity) (Object) this);
//$$         if (k != 0) cir.setReturnValue(Math.scalb(cir.getReturnValue(), k));
//$$     }
//$$ }
//#endif
