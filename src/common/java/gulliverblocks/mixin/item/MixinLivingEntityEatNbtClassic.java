//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinLivingEntityEatClassic} before 1.20.5: effects only for a whole bite, one item only when nothing is left (D451). */
//$$ @Mixin(LivingEntity.class)
//$$ public abstract class MixinLivingEntityEatNbtClassic {
//$$     @Shadow
//$$     private void addEatEffect(ItemStack stack, Level level, LivingEntity entity) {
//$$         throw new AssertionError();
//$$     }
//$$
//$$     @Redirect(method = "eat", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/LivingEntity;addEatEffect(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)V"))
//$$     private void gb$wholeEffects(LivingEntity self, ItemStack stack, Level level, LivingEntity entity) {
//$$         Portions.Bite b = Portions.current();
//$$         if (b == null || b.whole()) addEatEffect(stack, level, entity);
//$$     }
//$$
//$$     @Redirect(method = "eat", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
//$$     private void gb$consumeRest(ItemStack stack, int amount) {
//$$         if (Portions.finish(stack)) stack.shrink(amount);
//$$         else Portions.kept(true);
//$$     }
//$$ }
//#endif
