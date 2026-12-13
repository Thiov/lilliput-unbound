//#if FORGE && MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.server.level.ServerPlayer;
//$$ import net.minecraft.server.network.ServerGamePacketListenerImpl;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * NeoForge 1.20.1 puts the rider where its vehicle's move packet goes (a patch Forge 47.2+ dropped, so nothing to change is
//$$  * fine): the packet of a framed vehicle is in frame coordinates, the rider is a body of the world (D142).
//$$  */
//$$ @Mixin(ServerGamePacketListenerImpl.class)
//$$ public abstract class MixinVehicleRiderResyncForge {
//$$     @Redirect(method = "handleMoveVehicle", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;absMoveTo(DDDFF)V"))
//$$     private void gb$p3cRiderInWorld(ServerPlayer rider, double x, double y, double z, float yRot, float xRot) {
//$$         ScaleFrame.State s = ScaleFrame.activeFrame(rider.getRootVehicle());
//$$         Vec3 at = new Vec3(x, y, z);
//$$         if (s != null && s.frameLevel() != null) at = ScaleFrame.toWorld(s.frameLevel(), at);
//$$         rider.absMoveTo(at.x, at.y, at.z, yRot, xRot);
//$$     }
//$$ }
//#endif
