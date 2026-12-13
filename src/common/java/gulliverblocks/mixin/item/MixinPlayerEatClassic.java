//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.Portions;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.food.FoodProperties;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$
//$$ /** The food a bite gives before 1.21.2 (D451): the player's eat feeds its food data (FoodProperties.onConsume on the newer versions). */
//$$ @Mixin(Player.class)
//$$ public abstract class MixinPlayerEatClassic {
//$$     @ModifyArg(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
//$$     private FoodProperties gb$portion(FoodProperties food) {
//$$         return Portions.food(food);
//$$     }
//$$ }
//#endif
