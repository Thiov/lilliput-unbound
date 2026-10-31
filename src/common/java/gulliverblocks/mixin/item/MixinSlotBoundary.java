package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.Boundary;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Boundary stamping at menu slots (DESIGN.md 11.2, D29), first part: a
 * block entity's slot never takes a stamped stack (a 1/8 coal can't fuel a
 * normal furnace), and the slots of a block entity inside a lattice are
 * closed to players until the stamping view of P6.3b exists (D55): a menu
 * that handed out its unstamped items would turn 1/8 items into normal ones.
 */
@Mixin(Slot.class)
public abstract class MixinSlotBoundary {
    @Shadow
    @Final
    public Container container;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void gb$mayPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Integer k = Boundary.latticeOf(this.container);
        if (k == null) return;
        if (k != 0 || ItemScale.of(stack) != 0) cir.setReturnValue(false);
    }

    @Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
    private void gb$mayPickup(Player player, CallbackInfoReturnable<Boolean> cir) {
        Integer k = Boundary.latticeOf(this.container);
        if (k != null && k != 0) cir.setReturnValue(false);
    }
}
