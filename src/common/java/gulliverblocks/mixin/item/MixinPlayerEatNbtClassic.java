//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.food.FoodData;
//$$ import net.minecraft.world.item.Item;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinPlayerEatClassic} before 1.20.5, where the food data reads the stack's food itself (D451, D474). */
//$$ @Mixin(Player.class)
//$$ public abstract class MixinPlayerEatNbtClassic {
//$$     //#if FORGE
//$$     // loader patch: Forge's food data also takes the eater
//$$     @Redirect(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)V", remap = false))
//$$     private void gb$portion(FoodData data, Item item, ItemStack stack, net.minecraft.world.entity.LivingEntity eater) {
//$$         if (Portions.current() == null) data.eat(item, stack, eater);
//$$         else if (item.isEdible()) Portions.feed(data, stack.getFoodProperties(eater));
//$$     }
//$$     //#else
//$$     @Redirect(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;)V"))
//$$     private void gb$portion(FoodData data, Item item, ItemStack stack) {
//$$         if (Portions.current() == null) data.eat(item, stack);
//$$         else if (item.isEdible()) Portions.feed(data, item.getFoodProperties());
//$$     }
//$$     //#endif
//$$ }
//#endif
