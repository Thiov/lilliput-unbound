package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An anvil doesn't combine two items of different scales (DESIGN.md 11.1; round 3, D158). */
@Mixin(AnvilMenu.class)
public abstract class MixinAnvilMenu {
    @Inject(method = "createResult", at = @At("TAIL"))
    private void gb$r3tOneScale(CallbackInfo ci) {
        AnvilMenu self = (AnvilMenu) (Object) this;
        ResultContainer result = ((ItemCombinerMenuAccessor) this).gb$resultSlots();
        if (!Containers.oneScale(self.getSlot(0).getItem(), self.getSlot(1).getItem()) && !result.getItem(0).isEmpty()) {
            result.setItem(0, ItemStack.EMPTY);
            self.broadcastChanges();
        }
    }
}
