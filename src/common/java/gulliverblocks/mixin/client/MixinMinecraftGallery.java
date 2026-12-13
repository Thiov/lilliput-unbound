//#if MC >= 26.3
package gulliverblocks.mixin.client;

import gulliverblocks.client.GalleryShots;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The store-page pictures (GalleryShots, docs/status/R12-gallery.md): the plan runs every client tick, and pending
 * screenshots are taken from the frame the game renderer just finished. Does nothing unless
 * {@code -Dlilliput_unbound.gallery} is set.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftGallery {
    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$galleryTick(CallbackInfo ci) {
        if (GalleryShots.ENABLED) GalleryShots.tick();
    }

    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render()V", shift = At.Shift.AFTER))
    private void gb$galleryFrame(boolean advanceGameTime, CallbackInfo ci) {
        if (GalleryShots.ENABLED) GalleryShots.afterRender((Minecraft) (Object) this);
    }
}
//#endif
