package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeHandsClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Place sounds come from the server only (D397); the player scenario counts the ones the client played (client thread: TAIL). */
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListenerSoundR8 {
    @Inject(method = "handleSoundEvent", at = @At("TAIL"))
    private void gb$r8HeardSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        LatticeHandsClient.heard(packet.getSound());
    }
}
