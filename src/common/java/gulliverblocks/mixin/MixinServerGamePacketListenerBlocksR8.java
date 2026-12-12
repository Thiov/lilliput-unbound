package gulliverblocks.mixin;

import gulliverblocks.hands.LatticeScreens;
import net.minecraft.network.protocol.game.ServerboundJigsawGeneratePacket;
import net.minecraft.network.protocol.game.ServerboundSetCommandBlockPacket;
import net.minecraft.network.protocol.game.ServerboundSetJigsawBlockPacket;
import net.minecraft.network.protocol.game.ServerboundSetStructureBlockPacket;
//#if MC >= 1.21.2
import net.minecraft.network.protocol.game.ServerboundSetTestBlockPacket;
import net.minecraft.network.protocol.game.ServerboundTestInstanceBlockActionPacket;
//#else
//$$
//#endif
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The screens of lattice command, structure, jigsaw and test blocks (D395) send a lattice position; on the server
 * thread, vanilla's handler runs again with the player framed in the lattice level of the block it opened.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MixinServerGamePacketListenerBlocksR8 {
    private static final String SAME_THREAD =
            "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V";

    @Shadow
    public ServerPlayer player;

    private ServerGamePacketListenerImpl gb$r8self() {
        return (ServerGamePacketListenerImpl) (Object) this;
    }

    @Inject(method = "handleSetCommandBlock", at = @At(value = "INVOKE", target = SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void gb$r8CommandBlock(ServerboundSetCommandBlockPacket packet, CallbackInfo ci) {
        if (LatticeScreens.route(this.player, packet.getPos(), () -> gb$r8self().handleSetCommandBlock(packet))) ci.cancel();
    }

    @Inject(method = "handleSetStructureBlock", at = @At(value = "INVOKE", target = SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void gb$r8StructureBlock(ServerboundSetStructureBlockPacket packet, CallbackInfo ci) {
        if (LatticeScreens.route(this.player, packet.getPos(), () -> gb$r8self().handleSetStructureBlock(packet))) ci.cancel();
    }

    //#if MC >= 1.21.2
    @Inject(method = "handleSetTestBlock", at = @At(value = "INVOKE", target = SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void gb$r8TestBlock(ServerboundSetTestBlockPacket packet, CallbackInfo ci) {
        if (LatticeScreens.route(this.player, packet.position(), () -> gb$r8self().handleSetTestBlock(packet))) ci.cancel();
    }

    @Inject(method = "handleTestInstanceBlockAction", at = @At(value = "INVOKE", target = SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void gb$r8TestInstanceBlock(ServerboundTestInstanceBlockActionPacket packet, CallbackInfo ci) {
        if (LatticeScreens.route(this.player, packet.pos(), () -> gb$r8self().handleTestInstanceBlockAction(packet))) ci.cancel();
    }
    //#else
    //$$ // (no test blocks before 1.21.5)
    //#endif

    @Inject(method = "handleSetJigsawBlock", at = @At(value = "INVOKE", target = SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void gb$r8JigsawBlock(ServerboundSetJigsawBlockPacket packet, CallbackInfo ci) {
        if (LatticeScreens.route(this.player, packet.getPos(), () -> gb$r8self().handleSetJigsawBlock(packet))) ci.cancel();
    }

    @Inject(method = "handleJigsawGenerate", at = @At(value = "INVOKE", target = SAME_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void gb$r8JigsawGenerate(ServerboundJigsawGeneratePacket packet, CallbackInfo ci) {
        if (LatticeScreens.route(this.player, packet.getPos(), () -> gb$r8self().handleJigsawGenerate(packet))) ci.cancel();
    }
}
