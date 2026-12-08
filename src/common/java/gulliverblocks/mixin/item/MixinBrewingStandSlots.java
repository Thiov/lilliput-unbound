package gulliverblocks.mixin.item;

import gulliverblocks.item.Boundary;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A brewing stand's menu slots take only items of the stand's scale
 * (DESIGN.md 11.2; round 4, D212): the three slot classes override
 * {@code Slot.mayPlace} without calling it. They are private nested classes,
 * so they are named as strings.
 */
@Mixin(targets = {
        "net.minecraft.world.inventory.BrewingStandMenu$PotionSlot",
        "net.minecraft.world.inventory.BrewingStandMenu$IngredientsSlot",
        "net.minecraft.world.inventory.BrewingStandMenu$FuelSlot"})
public abstract class MixinBrewingStandSlots {
    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void gb$r4tScale(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!Boundary.slotTakes(((Slot) (Object) this).container, stack)) cir.setReturnValue(false);
    }
}
