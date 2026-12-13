//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.food.FoodProperties;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** A bite before 1.21.2 (D451): the food's effects only with a whole one, the item consumed only when nothing is left. */
//$$ @Mixin(LivingEntity.class)
//$$ public abstract class MixinLivingEntityEatClassic {
//$$     @Shadow
//$$     protected abstract void addEatEffect(FoodProperties food);
//$$
//$$     @Redirect(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addEatEffect(Lnet/minecraft/world/food/FoodProperties;)V"))
//$$     private void gb$wholeEffects(LivingEntity self, FoodProperties food) {
//$$         Portions.Bite b = Portions.current();
//$$         if (b == null || b.whole()) addEatEffect(food);
//$$     }
//$$
//$$     @Redirect(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
//$$     private void gb$consumeRest(ItemStack stack, int amount, LivingEntity owner) {
//$$         if (Portions.finish(stack)) stack.consume(amount, owner);
//$$         else Portions.kept(true);
//$$     }
//$$ }
//#endif
