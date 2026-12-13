//#if MC >= 26.3
package gulliverblocks.mixin.client;

import gulliverblocks.client.GalleryShots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The store-page pictures (GalleryShots, docs/status/R12-gallery.md): with {@code hide on} the local player is not
 * drawn at all (body, held items, shadow), the same frame otherwise, so a pair of frames differs by exactly the
 * player (D464) even in third person, where Gulliver draws the glider paper in the hand. Does nothing unless
 * {@code -Dlilliput_unbound.gallery} is set and the plan hid the player.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class MixinEntityRenderDispatcherGallery {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void gb$galleryHideSelf(Entity entity, Frustum culler, double camX, double camY, double camZ, float partialTicks,
                                    CallbackInfoReturnable<Boolean> cir) {
        if (GalleryShots.ENABLED && GalleryShots.hideSelf && entity == Minecraft.getInstance().player) cir.setReturnValue(false);
    }
}
//#endif
