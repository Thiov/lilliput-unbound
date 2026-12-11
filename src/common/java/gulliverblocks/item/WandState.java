package gulliverblocks.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * What a Lattice Wand carries (DESIGN.md 25.1, D303): one block type as volume (in 1/32-block units:
 * a block of lattice k is 8^(k+5) units, a normal block 32,768), the size dial (a lattice, or unset:
 * the holder's own size), the bond (its player and the ticks carried by that player) and charges
 * for resizing living things. Pure arithmetic here, unit-tested.
 */
public record WandState(String block, long volume, int dial, boolean dialSet, Optional<UUID> owner, long bond, float charges) {
    public static final WandState EMPTY = new WandState("", 0L, 0, false, Optional.empty(), 0L, 16.0F);

    public static final Codec<WandState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("block", "").forGetter(WandState::block),
            Codec.LONG.optionalFieldOf("volume", 0L).forGetter(WandState::volume),
            Codec.INT.optionalFieldOf("dial", 0).forGetter(WandState::dial),
            Codec.BOOL.optionalFieldOf("dial_set", false).forGetter(WandState::dialSet),
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(WandState::owner),
            Codec.LONG.optionalFieldOf("bond", 0L).forGetter(WandState::bond),
            Codec.FLOAT.optionalFieldOf("charges", 16.0F).forGetter(WandState::charges)).apply(i, WandState::new));

    /** Volume of one block of lattice k (k from -5 to 5): 8^(k+5) units. */
    public static long units(int k) {
        return 1L << (3 * (Math.max(-5, Math.min(5, k)) + 5));
    }

    /** Charges the wand holds after {@code bond} ticks with its player: 16, one more per minute, up to 256 (owner). */
    public static float capacity(long bond) {
        return (float) Math.min(256L, 16L + Math.max(0L, bond) / 1200L);
    }

    /** Ticks per charge regained: 200 (10 s) at first, down to 20 (1 s) over four hours of bond. */
    public static long interval(long bond) {
        return Math.max(20L, 200L - Math.max(0L, bond) * 180L / 288000L);
    }

    /** Recharging: bonded and below its capacity (D306: the charge bar shows, the wand's tip is grey, D362). */
    public boolean recharging() {
        return owner.isPresent() && charges < capacity(bond);
    }

    public WandState withVolume(String block, long volume) {
        return new WandState(volume <= 0L ? "" : block, Math.max(0L, volume), dial, dialSet, owner, bond, charges);
    }

    public WandState withDial(int k) {
        return new WandState(block, volume, k, true, owner, bond, charges);
    }

    public WandState withCharges(float c) {
        return new WandState(block, volume, dial, dialSet, owner, bond, Math.max(0.0F, Math.min(capacity(bond), c)));
    }

    /** {@code ticks} more with its player: the bond grows and charges come back. */
    public WandState carried(UUID player, long ticks) {
        if (owner.isEmpty()) return new WandState(block, volume, dial, dialSet, Optional.of(player), 0L, charges);
        if (!owner.get().equals(player)) return this;
        long b = bond + ticks;
        float c = Math.min(capacity(b), charges + (float) ticks / interval(b));
        return new WandState(block, volume, dial, dialSet, owner, b, c);
    }
}
