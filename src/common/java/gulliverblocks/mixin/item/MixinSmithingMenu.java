package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.ScaledRecipes;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
//#if MC >= 1.20.5
import net.minecraft.world.item.crafting.SmithingRecipeInput;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The smithing table's result has its inputs' scale (DESIGN.md 11.1); mixed inputs already match nothing. */
@Mixin(SmithingMenu.class)
public abstract class MixinSmithingMenu {
    //#if MC >= 1.20.5
    @Shadow
    private SmithingRecipeInput createRecipeInput() {
        throw new AssertionError();
    }
    //#else
    //$$ @Unique
    //$$ private net.minecraft.world.Container createRecipeInput() {
    //$$     return ((ItemCombinerMenuAccessor) this).gb$inputSlots();
    //$$ }
    //#endif

    @Inject(method = "createResult", at = @At("TAIL"))
    private void gb$stampResult(CallbackInfo ci) {
        int k = ScaledRecipes.scaleOf(createRecipeInput());
        ItemStack result = ((ItemCombinerMenuAccessor) this).gb$resultSlots().getItem(0);
        if (!result.isEmpty() && k != 0 && k != ScaledRecipes.MIXED && ItemScale.of(result) != k) {
            ((ItemCombinerMenuAccessor) this).gb$resultSlots().setItem(0, ScaledRecipes.stamp(k, result));
        }
    }
}
