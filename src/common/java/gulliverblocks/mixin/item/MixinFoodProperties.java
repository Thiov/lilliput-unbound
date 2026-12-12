//#if MC >= 1.21.2
package gulliverblocks.mixin.item;

import gulliverblocks.item.Portions;
import net.minecraft.world.food.FoodProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Nutrition and saturation of a bite times taken x D (DESIGN.md 10.3). */
@Mixin(FoodProperties.class)
public abstract class MixinFoodProperties {
    @ModifyArg(method = "onConsume", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
    private FoodProperties gb$portion(FoodProperties food) {
        return Portions.food(food);
    }
}
//#endif
