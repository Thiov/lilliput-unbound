package gulliverblocks.mixin.item;

import gulliverblocks.item.ScaledRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Crafting remainders (buckets, bottles) keep the ingredients' scale (DESIGN.md 11.1). */
@Mixin(ResultSlot.class)
public abstract class MixinResultSlot {
    //#if MC >= 1.21.2
    @Inject(method = "getRemainingItems", at = @At("RETURN"))
    private void gb$stampRemainders(CraftingInput input, Level level, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
        ScaledRecipes.stampAll(ScaledRecipes.scaleOf(input), cir.getReturnValue());
    }
    //#else
    //$$ // before 1.21.2 the remainders come from the recipe manager, in onTake
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "onTake", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/item/crafting/RecipeManager;getRemainingItemsFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Lnet/minecraft/core/NonNullList;"))
    //$$ @SuppressWarnings({"unchecked", "rawtypes"})
    //$$ private NonNullList<ItemStack> gb$stampRemainders(net.minecraft.world.item.crafting.RecipeManager recipes, net.minecraft.world.item.crafting.RecipeType type,
    //$$                                                 net.minecraft.world.item.crafting.RecipeInput input, Level level) {
    //$$     NonNullList<ItemStack> out = recipes.getRemainingItemsFor(type, input, level);
    //#if MC >= 1.20.5
    //$$     if (input instanceof CraftingInput craft) ScaledRecipes.stampAll(ScaledRecipes.scaleOf(craft), out);
    //#else
    //$$     ScaledRecipes.stampAll(ScaledRecipes.scaleOf(input), out);
    //#endif
    //$$     return out;
    //$$ }
    //#endif
}
