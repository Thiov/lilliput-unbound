package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A grindstone doesn't combine two items of different scales (DESIGN.md 11.1; round 3, D158). */
@Mixin(GrindstoneMenu.class)
public abstract class MixinGrindstoneMenu {
    @Shadow
    @Final
    private Container repairSlots;
    @Shadow
    @Final
    private Container resultSlots;

    @Inject(method = "createResult", at = @At("TAIL"))
    private void gb$r3tOneScale(CallbackInfo ci) {
        if (!Containers.oneScale(repairSlots.getItem(0), repairSlots.getItem(1)) && !resultSlots.getItem(0).isEmpty()) {
            resultSlots.setItem(0, ItemStack.EMPTY);
            ((GrindstoneMenu) (Object) this).broadcastChanges();
        }
    }
}
