package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A loom makes nothing from a banner, dye and pattern of different scales (DESIGN.md 11.1; round 3, D158); its result has the banner's. */
@Mixin(LoomMenu.class)
public abstract class MixinLoomMenu {
    @Shadow
    @Final
    private Slot bannerSlot;
    @Shadow
    @Final
    private Slot dyeSlot;
    @Shadow
    @Final
    private Slot patternSlot;
    @Shadow
    @Final
    private Slot resultSlot;

    @Inject(method = "setupResultSlot", at = @At("TAIL"))
    private void gb$r3tOneScale(Holder<BannerPattern> pattern, CallbackInfo ci) {
        if (!Containers.oneScale(bannerSlot.getItem(), dyeSlot.getItem(), patternSlot.getItem()) && !resultSlot.getItem().isEmpty()) {
            resultSlot.set(ItemStack.EMPTY);
        }
    }
}
