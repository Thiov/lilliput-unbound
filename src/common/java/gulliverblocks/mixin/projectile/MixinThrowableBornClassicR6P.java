//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** Before 1.21.2 a thrown item (snowball, egg, pearl, potion) is born at its item's scale when it is given it, before it is shot (D450). */
//$$ @Mixin(ThrowableItemProjectile.class)
//$$ public abstract class MixinThrowableBornClassicR6P {
//$$     @Inject(method = "setItem", at = @At("RETURN"))
//$$     private void gb$r6pBorn(ItemStack stack, CallbackInfo ci) {
//$$         ThrowableItemProjectile self = (ThrowableItemProjectile) (Object) this;
//$$         if (!self.level().isClientSide()) ProjectileScale.born(self, stack);
//$$     }
//$$ }
//#endif
