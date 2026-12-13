//#if MC >= 26.3
package gulliverblocks.mixin.client;

import gulliverblocks.client.DebugSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The debug skin (DebugSkin, docs/status/R12-gallery.md): the local player's skin is the PNG named by
 * {@code -Dlilliput_unbound.skin}; everything that draws the player (world, first-person arms, screens) asks here.
 * Does nothing unless that property is set.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayerDebugSkin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void gb$debugSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        if (!DebugSkin.ENABLED || (Object) this != Minecraft.getInstance().player) return;
        PlayerSkin skin = DebugSkin.skin();
        if (skin != null) cir.setReturnValue(skin);
    }
}
//#endif
