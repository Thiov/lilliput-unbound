package gulliverblocks.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Which lattice level of the player's dimension a packet is about: lattice
 * k, and for a fine lattice the tile (DESIGN.md 5.3; 0, 0 for coarse ones).
 * The dimension is always the receiving player's current one.
 */
public record LatticeKey(int lattice, int tileX, int tileZ) {
    public void write(FriendlyByteBuf buf) {
        buf.writeByte(lattice);
        buf.writeVarInt(tileX);
        buf.writeVarInt(tileZ);
    }

    public static LatticeKey read(FriendlyByteBuf buf) {
        return new LatticeKey(buf.readByte(), buf.readVarInt(), buf.readVarInt());
    }
}
