//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.api.ItemScale;
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * Before 1.21.2 there are no consumable or use-remainder components: eating and drinking is the item's own
//$$  * finishUsingItem. Its bite (DESIGN.md 10.3) is taken around it, and the bowl, bottle or bucket it hands back, or puts
//$$  * into the inventory, has the scale of what was consumed (10.4), as MixinConsumable and MixinItemStackRemainder do
//$$  * on the newer versions (D451).
//$$  */
//$$ @Mixin(ItemStack.class)
//$$ public abstract class MixinItemStackConsumeClassic {
//$$     @Inject(method = "finishUsingItem", at = @At("HEAD"))
//$$     private void gb$biteStart(Level level, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
//$$         ItemStack self = (ItemStack) (Object) this;
//$$         Portions.begin(user, self);
//$$         Portions.remainderScale(ItemScale.of(self));
//$$         Portions.kept(false);
//$$     }
//$$
//$$     @Inject(method = "finishUsingItem", at = @At("RETURN"), cancellable = true)
//$$     private void gb$biteEnd(Level level, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
//$$         Portions.end();
//$$         int k = Portions.remainderScale(0);
//$$         boolean kept = Portions.kept();
//$$         Portions.kept(false);
//$$         ItemStack out = cir.getReturnValue();
//$$         // a bite that left a portion keeps the item (1.21.1's stew would hand back its bowl)
//$$         if (kept) cir.setReturnValue((ItemStack) (Object) this);
//$$         else if (k != 0 && out != (Object) this && !out.isEmpty() && ItemScale.of(out) == 0) cir.setReturnValue(ItemScale.with(out, k));
//$$     }
//$$ }
//#endif
