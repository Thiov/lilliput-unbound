package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Brewing stands and crafters, which have their own {@code canPlaceItem}, never take a stamped stack either (D29). */
@Mixin({BrewingStandBlockEntity.class, CrafterBlockEntity.class})
public abstract class MixinMachineBoundary {
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void gb$noStamps(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (ItemScale.of(stack) != 0) cir.setReturnValue(false);
    }
}
