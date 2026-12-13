//#if MC >= 26.3
package gulliverblocks.mixin.client;

import gulliverblocks.client.GalleryShots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.quickplay.QuickPlay;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The store-page pictures (GalleryShots, docs/status/R12-gallery.md) start with {@code --quickPlaySingleplayer
 * gallery}; when that world doesn't exist yet it is created with normal generation and the gallery's seed. Does
 * nothing unless {@code -Dlilliput_unbound.gallery} is set.
 */
@Mixin(QuickPlay.class)
public abstract class MixinQuickPlayGallery {
    @Inject(method = "joinSingleplayerWorld", at = @At("HEAD"), cancellable = true)
    private static void gb$createGalleryWorld(Minecraft minecraft, @Nullable String identifier, CallbackInfo ci) {
        if (GalleryShots.ENABLED && GalleryShots.createWorld(minecraft, identifier)) ci.cancel();
    }
}
//#endif
