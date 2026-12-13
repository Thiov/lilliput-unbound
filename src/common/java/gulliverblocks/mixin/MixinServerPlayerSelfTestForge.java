//#if FORGE
//$$ package gulliverblocks.mixin;
//$$
//$$ import com.mojang.authlib.GameProfile;
//$$ import gulliverblocks.debug.SelfTest;
//$$ import net.minecraft.network.Connection;
//$$ import net.minecraft.network.protocol.PacketFlow;
//$$ import net.minecraft.server.MinecraftServer;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.server.network.ServerGamePacketListenerImpl;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * Self-test runs only: Forge 1.20.1's block-break hook sends to the player without asking whether it has a connection, so a
//$$  * self-test player made without one gets a connection to nobody (D479).
//$$  */
//$$ @Mixin(ServerPlayer.class)
//$$ public abstract class MixinServerPlayerSelfTestForge {
//$$     @Inject(method = "<init>", at = @At("TAIL"))
//$$     private void gb$selfTestConnection(MinecraftServer server, ServerLevel level, GameProfile profile, CallbackInfo ci) {
//$$         if (SelfTest.ENABLED && server.isDedicatedServer())
//$$             new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), (ServerPlayer) (Object) this);
//$$     }
//$$ }
//#endif
