//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.migrate.Legacy;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinItemStackLegacy} before 1.20.5, where every saved stack is read by {@code ItemStack.of} (D174). */
//$$ @Mixin(ItemStack.class)
//$$ public abstract class MixinItemStackLegacyClassic {
//$$     @Inject(method = "of", at = @At("RETURN"), cancellable = true)
//$$     private static void gb$p8sLegacy(CompoundTag tag, CallbackInfoReturnable<ItemStack> cir) {
//$$         ItemStack read = cir.getReturnValue(), now = Legacy.convert(read);
//$$         if (now != read) cir.setReturnValue(now);
//$$     }
//$$ }
//#endif
