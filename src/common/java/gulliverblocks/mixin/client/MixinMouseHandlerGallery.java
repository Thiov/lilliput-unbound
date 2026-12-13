//#if MC >= 26.3
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.platform.Window;
import gulliverblocks.client.GalleryShots;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The store-page pictures (GalleryShots, docs/status/R12-gallery.md): where screens think the mouse is, while a plan
 * set it ({@code mouse FX FY}), so a screen that follows the mouse (Gulliver's starter picker turns its model toward
 * it) is the same in every picture whatever the real pointer does. Does nothing unless {@code -Dlilliput_unbound.gallery}
 * is set and the plan placed the mouse.
 */
@Mixin(MouseHandler.class)
public abstract class MixinMouseHandlerGallery {
    @Inject(method = "getScaledXPos(Lcom/mojang/blaze3d/platform/Window;)D", at = @At("HEAD"), cancellable = true)
    private void gb$galleryMouseX(Window window, CallbackInfoReturnable<Double> cir) {
        if (GalleryShots.ENABLED && GalleryShots.mouseX >= 0.0D) cir.setReturnValue(GalleryShots.mouseX * window.getGuiScaledWidth());
    }

    @Inject(method = "getScaledYPos(Lcom/mojang/blaze3d/platform/Window;)D", at = @At("HEAD"), cancellable = true)
    private void gb$galleryMouseY(Window window, CallbackInfoReturnable<Double> cir) {
        if (GalleryShots.ENABLED && GalleryShots.mouseY >= 0.0D) cir.setReturnValue(GalleryShots.mouseY * window.getGuiScaledHeight());
    }
}
//#endif
