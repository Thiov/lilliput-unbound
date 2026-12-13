//#if FORGE && MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.network.Connection;
//$$ import net.minecraftforge.network.ConnectionData;
//$$ import net.minecraftforge.network.NetworkHooks;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * Self-test players with a connection have one without a netty channel: to Forge (and to a mod that asks it, as Gulliver does
//$$  * when a body changes size) the other side of it has no channels at all (D479).
//$$  */
//$$ @Mixin(value = NetworkHooks.class, remap = false)
//$$ public abstract class MixinNetworkHooksNoChannel {
//$$     @Inject(method = "getConnectionData", at = @At("HEAD"), cancellable = true)
//$$     private static void gb$noChannel(Connection connection, CallbackInfoReturnable<ConnectionData> cir) {
//$$         if (connection.channel() == null) cir.setReturnValue(null);
//$$     }
//$$
//$$     @Inject(method = "getChannelList", at = @At("HEAD"), cancellable = true)
//$$     private static void gb$noChannelList(Connection connection, CallbackInfoReturnable<net.minecraftforge.network.MCRegisterPacketHandler.ChannelList> cir) {
//$$         if (connection.channel() == null) cir.setReturnValue(null);
//$$     }
//$$ }
//#endif
