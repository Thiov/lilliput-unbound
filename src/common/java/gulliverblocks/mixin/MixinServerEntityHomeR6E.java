package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import gulliverblocks.network.EntityPayloads;
import gulliverblocks.platform.Services;
import net.minecraft.network.protocol.Packet;
//#if MC >= 1.20.5
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
//#endif
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * The home lattice of a scaled thing reaches the client with the thing itself (D343): its tag lives on the server
 * only, and the client drew boats, carts, crystals, frames and paintings of a lattice at full size. Sent in the same
 * bundle as the add packet, so the client never shows it at the wrong size.
 */
@Mixin(ServerEntity.class)
public abstract class MixinServerEntityHomeR6E {
    @Shadow
    @Final
    private Entity entity;

    //#if MC >= 1.20.5
    @Inject(method = "sendPairingData", at = @At("TAIL"))
    //#if MC >= 1.21.2 || FABRIC || FORGE
    private void gb$r6eSendHome(ServerPlayer player, Consumer<Packet<? super ClientGamePacketListener>> broadcast, CallbackInfo ci) {
    //#else
    //$$ // NeoForge 21.1 hands its pairing packets to an acceptor of packets and payloads
    //$$ private void gb$r6eSendHome(ServerPlayer player, net.neoforged.neoforge.network.bundle.PacketAndPayloadAcceptor<ClientGamePacketListener> broadcast,
    //$$                             CallbackInfo ci) {
    //#endif
        if (!EntityItems.drawnAtScale(entity)) return;
        int k = EntityItems.home(entity);
        if (k == 0) return;
        EntityPayloads.Home home = new EntityPayloads.Home(entity.getId(), k);
        //#if FORGE
        //$$ // Forge's payload channels send their own packet (vanilla's can't encode a channel's payload)
        //$$ if (Services.platform().canSend(player, home)) broadcast.accept(gulliverblocks.forge.ForgeNetworking.packet(home));
        //#else
        if (Services.platform().canSend(player, home)) broadcast.accept(new ClientboundCustomPayloadPacket(home));
        //#endif
    }
    //#else
    //$$ /** Before 1.20.5 the pairing packets are vanilla's only: ours goes right after their bundle. */
    //$$ @Inject(method = "addPairing", at = @At("TAIL"))
    //$$ private void gb$r6eSendHome(ServerPlayer player, CallbackInfo ci) {
    //$$     if (!EntityItems.drawnAtScale(entity)) return;
    //$$     int k = EntityItems.home(entity);
    //$$     if (k != 0) Services.platform().sendToPlayer(player, new EntityPayloads.Home(entity.getId(), k));
    //$$ }
    //#endif
}
