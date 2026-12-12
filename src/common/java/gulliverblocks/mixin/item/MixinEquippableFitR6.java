//#if MC >= 1.21.2
package gulliverblocks.mixin.item;

import gulliverblocks.item.Carrying;
import gulliverblocks.item.ItemLaws;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Putting armor or a glider on by use (right click) checks the fit (D313): only the body's own lattice.
 * Vanilla's swap asks no {@code isEquippableInSlot}; without this the armor would go on and come off again
 * on the next tick ({@code ItemLaws.tickPlayer}).
 */
@Mixin(Equippable.class)
public abstract class MixinEquippableFitR6 {
    @Inject(method = "swapWithEquipmentSlot", at = @At("HEAD"), cancellable = true)
    private void gb$r6iFit(ItemStack inHand, Player player, CallbackInfoReturnable<InteractionResult> cir) {
        if (!ItemLaws.fits(player, inHand)) {
            Carrying.doesntFit(player, inHand);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
//#endif
