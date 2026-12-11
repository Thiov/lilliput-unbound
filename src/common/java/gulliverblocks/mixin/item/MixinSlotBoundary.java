package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.Boundary;
import gulliverblocks.item.StampedView;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Boundary stamping at menu slots (DESIGN.md 11.2, D29, D55): a slot of a
 * block entity inside a lattice sees it through its {@link StampedView}
 * (stamped out, stripped in) and takes only stacks of the lattice's scale;
 * a slot of a block entity in the world takes only scale-0 stacks (a 1/8
 * coal can't go into a normal furnace). Storage (chests, barrels, shulker
 * boxes) also takes smaller stacks (D408): a 1/8 coal goes into a normal chest.
 */
@Mixin(Slot.class)
public abstract class MixinSlotBoundary {
    @Shadow
    @Final
    @Mutable
    public Container container;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void gb$view(Container container, int slot, int x, int y, CallbackInfo ci) {
        this.container = StampedView.of(container);
    }

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void gb$mayPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        // storage also takes smaller stacks (D408)
        if (this.container instanceof StampedView v) {
            if (!Boundary.menuTakes(v, v.lattice(), stack)) cir.setReturnValue(false);
            return;
        }
        Integer k = Boundary.latticeOf(this.container);
        if (k != null && !Boundary.menuTakes(this.container, k, stack)) cir.setReturnValue(false);
    }
}
