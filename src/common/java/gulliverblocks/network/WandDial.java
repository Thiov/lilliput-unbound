package gulliverblocks.network;

import gulliverblocks.GulliverBlocks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serverbound: the Lattice Wand's size dial turned one step (sneak + scroll, DESIGN.md 25.1). */
public record WandDial(int delta) implements GBPayload {
    public static final CustomPacketPayload.Type<WandDial> ID = new CustomPacketPayload.Type<>(GulliverBlocks.id("wand_dial"));

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(delta);
    }

    public static WandDial read(FriendlyByteBuf buf) {
        return new WandDial(buf.readVarInt());
    }

    @Override
    public Type<WandDial> type() {
        return ID;
    }
}
