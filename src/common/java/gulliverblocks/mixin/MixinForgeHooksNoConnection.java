//#if FORGE && MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.network.protocol.Packet;
//$$ import net.minecraft.server.network.ServerGamePacketListenerImpl;
//$$ import net.minecraftforge.common.ForgeHooks;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** Forge 1.20.1's block-break hook tells the player's client without asking whether it has one: the self-test's players have none (D479). */
//$$ @Mixin(value = ForgeHooks.class, remap = false)
//$$ public abstract class MixinForgeHooksNoConnection {
//$$     @Redirect(method = "onBlockBreakEvent", at = @At(value = "INVOKE", remap = true,
//$$             target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
//$$     private static void gb$send(ServerGamePacketListenerImpl connection, Packet<?> packet) {
//$$         if (connection != null) connection.send(packet);
//$$     }
//$$ }
//#endif
