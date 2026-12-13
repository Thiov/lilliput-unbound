package gulliverblocks.mixin.client;

import gulliverblocks.client.FramePredictionCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The frame prediction check (scripts/framecheck.sh) counts the position
 * corrections the server sends the client. Does nothing unless
 * {@code -Dlilliput_unbound.framecheck=true}. The handler runs twice per
 * packet (network thread, then client thread): only the second counts.
 */
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListenerFrameCheck {
    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void gb$r5fCountCorrection(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        if (FramePredictionCheck.ENABLED && Minecraft.getInstance().isSameThread()) FramePredictionCheck.onCorrection();
    }
}
