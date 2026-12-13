//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.api.ItemScale;
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.entity.projectile.Arrow;
//$$ import net.minecraft.world.entity.projectile.SpectralArrow;
//$$ import net.minecraft.world.entity.projectile.ThrownTrident;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** The pickup rule of {@code MixinAbstractArrowScaleR6P} before 1.20.5, where each arrow makes its item itself. */
//$$ @Mixin({Arrow.class, SpectralArrow.class, ThrownTrident.class})
//$$ public abstract class MixinArrowPickupClassicR6P {
//$$     @Inject(method = "getPickupItem", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r6pPickup(CallbackInfoReturnable<ItemStack> cir) {
//$$         int k = ProjectileScale.lattice((AbstractArrow) (Object) this);
//$$         ItemStack s = cir.getReturnValue();
//$$         if (k != 0 && !s.isEmpty() && ItemScale.of(s) == 0) cir.setReturnValue(ItemScale.with(s, k));
//$$     }
//$$ }
//#endif
