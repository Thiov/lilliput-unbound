package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A furnace never takes a stamped stack (D29): the check every hopper and
 * transfer API (Fabric {@code InventoryStorage}, NeoForge's container
 * wrappers) makes before inserting. Inside a lattice the boundary strips
 * the stamp first, so only foreign scales are refused.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class MixinFurnaceBoundary {
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void gb$noStamps(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (ItemScale.of(stack) != 0) cir.setReturnValue(false);
    }
}
