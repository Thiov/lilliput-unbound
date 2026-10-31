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
    @Inject(method = "getRemainingItems", at = @At("RETURN"))
    private void gb$stampRemainders(CraftingInput input, Level level, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
        ScaledRecipes.stampAll(ScaledRecipes.scaleOf(input), cir.getReturnValue());
    }
}
