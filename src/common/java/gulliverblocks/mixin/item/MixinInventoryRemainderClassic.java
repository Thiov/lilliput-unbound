//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.entity.player.Inventory;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * The container an item being consumed puts into the inventory before 1.21.2 (a honey bottle's bottle, D451): of the
//$$  * consumed item's scale, and none when the bite left a portion (nothing was used up).
//$$  */
//$$ @Mixin(Inventory.class)
//$$ public abstract class MixinInventoryRemainderClassic {
//$$     @Inject(method = "add(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
//$$     private void gb$noRemainderForAPortion(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
//$$         if (Portions.kept() && Portions.isRemainder(stack)) cir.setReturnValue(true);
//$$     }
//$$
//$$     @ModifyVariable(method = "add(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), argsOnly = true)
//$$     private ItemStack gb$remainderAtScale(ItemStack stack) {
//$$         return Portions.remainder(stack);
//$$     }
//$$ }
//#endif
