package gulliverblocks.mixin.item;

import gulliverblocks.item.ScaledRecipes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
//#if MC >= 1.20.5
import net.minecraft.world.item.crafting.RecipeHolder;
//#endif
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The crafting result (2x2 grid and crafting table) is stamped with the ingredients' scale (DESIGN.md 11.1). */
@Mixin(CraftingMenu.class)
public abstract class MixinCraftingMenu {
    @Unique
    private static int gb$scale;

    @Inject(method = "slotChangedCraftingGrid", at = @At("HEAD"))
    //#if MC >= 1.21.2
    private static void gb$gridScale(AbstractContainerMenu menu, ServerLevel level, Player player, CraftingContainer container,
    //#else
    //$$ private static void gb$gridScale(AbstractContainerMenu menu, net.minecraft.world.level.Level level, Player player, CraftingContainer container,
    //#endif
    //#if MC >= 1.20.5
                                     ResultContainer result, @Nullable RecipeHolder<CraftingRecipe> hint, CallbackInfo ci) {
    //#else
    //$$                                  ResultContainer result, CallbackInfo ci) {
    //#endif
        gb$scale = ScaledRecipes.scaleOf(container.asCraftInput());
    }

    @ModifyArg(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V"), index = 1)
    private static ItemStack gb$stampResult(ItemStack result) {
        return ScaledRecipes.stamp(gb$scale, result);
    }
}
