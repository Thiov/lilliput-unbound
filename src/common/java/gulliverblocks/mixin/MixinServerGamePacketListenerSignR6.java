package gulliverblocks.mixin;

import gulliverblocks.hands.LatticeScreens;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** The text of a lattice sign the player edited is saved in its lattice level (D321); vanilla looked the position up in the world. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MixinServerGamePacketListenerSignR6 {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "updateSignText", at = @At("HEAD"), cancellable = true)
    private void gb$r6LatticeSignText(ServerboundSignUpdatePacket packet, List<FilteredText> lines, CallbackInfo ci) {
        //#if MC >= 26.3
        if (LatticeScreens.updateSign(this.player, packet.pos(), packet.slot(), lines)) {
        //#else
        //$$ if (LatticeScreens.updateSign(this.player, packet.getPos(), packet.isFrontText(), lines)) {
        //#endif
            this.player.resetLastActionTime();
            ci.cancel();
        }
    }
}
