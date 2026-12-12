//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import io.netty.buffer.Unpooled;
//$$ import net.minecraft.network.FriendlyByteBuf;
//$$ import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
//$$ import net.minecraft.world.phys.Vec3;
//$$
//$$ /** Packets the self-tests send that 1.21.1 only makes from an entity: made through their own codec. */
//$$ public final class Packets {
//$$     private Packets() {}
//$$
//$$     /** 1.21.2's ServerboundMoveVehiclePacket(position, yRot, xRot, onGround); 1.21.1's has no ground flag. */
//$$     public static ServerboundMoveVehiclePacket moveVehicle(Vec3 to, float yRot, float xRot, boolean onGround) {
//$$         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
//$$         buf.writeDouble(to.x);
//$$         buf.writeDouble(to.y);
//$$         buf.writeDouble(to.z);
//$$         buf.writeFloat(yRot);
//$$         buf.writeFloat(xRot);
//$$         return ServerboundMoveVehiclePacket.STREAM_CODEC.decode(buf);
//$$     }
//$$ }
//#endif
