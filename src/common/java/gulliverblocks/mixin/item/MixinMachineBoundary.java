package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
//#if MC >= 1.20.5
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Brewing stands and crafters, which have their own {@code canPlaceItem}, never take a stamped stack either (D29). */
//#if MC >= 1.20.5
@Mixin({BrewingStandBlockEntity.class, CrafterBlockEntity.class})
//#else
//$$ @Mixin(BrewingStandBlockEntity.class)
//#endif
public abstract class MixinMachineBoundary {
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void gb$noStamps(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (ItemScale.of(stack) != 0) cir.setReturnValue(false);
    }
}
