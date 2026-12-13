package gulliverblocks.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Marker for Lilliput Unbound' custom packets; one record per packet in {@link LatticePayloads}. */
public interface GBPayload extends CustomPacketPayload {
    void write(FriendlyByteBuf buf);
}
