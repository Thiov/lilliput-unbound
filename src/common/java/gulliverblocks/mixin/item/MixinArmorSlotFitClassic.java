//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.ItemLaws;
//$$ import net.minecraft.world.entity.EquipmentSlot;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * Armor only at your own size (D313) in the inventory's armor slots before 1.21.2, which have no
//$$  * LivingEntity.isEquippableInSlot (MixinLivingEntityEquip on the newer versions).
//$$  */
//$$ @Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
//$$ public abstract class MixinArmorSlotFitClassic {
//$$     @Shadow
//$$     @Final
//$$     private LivingEntity owner;
//$$
//$$     @Shadow
//$$     @Final
//$$     private EquipmentSlot slot;
//$$
//$$     @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
//$$     private void gb$fits(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
//$$         if (!ItemLaws.mayEquip(owner, stack, slot)) cir.setReturnValue(false);
//$$     }
//$$ }
//#endif
