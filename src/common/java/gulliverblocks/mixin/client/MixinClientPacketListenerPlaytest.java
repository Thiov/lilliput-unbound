package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticePlayerScenario;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The player scenario (round 5) counts the server's position corrections:
 * every player position packet the client applies (the handler runs once on
 * the network thread, which only hands it on, and once on the client thread).
 * Does nothing unless {@code -Dlilliput_unbound.playtest=true}.
 */
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListenerPlaytest {
    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void gb$r5CountCorrection(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        if (LatticePlayerScenario.ENABLED && Minecraft.getInstance().isSameThread()) LatticePlayerScenario.corrections++;
    }

    /** The server's corrections of a vehicle the player steers (R7 entities, D380). */
    @Inject(method = "handleMoveVehicle", at = @At("HEAD"))
    private void gb$r7eCountVehicleCorrection(ClientboundMoveVehiclePacket packet, CallbackInfo ci) {
        if (LatticePlayerScenario.ENABLED && Minecraft.getInstance().isSameThread()) LatticePlayerScenario.vehicleCorrections++;
    }
}
