package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledItems;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The scale badge in the lower-left corner of every item slot (DESIGN.md
 * 10.1; round 5, D262): hotbar, inventories, containers and creative tabs
 * all draw their slots' decorations here.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class MixinGuiGraphicsExtractorR5 {
    @Inject(method = "itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
    private void gb$r5iBadge(Font font, ItemStack stack, int x, int y, @Nullable String countText, CallbackInfo ci) {
        ScaledItems.badge((GuiGraphicsExtractor) (Object) this, font, stack, x, y);
    }
}
