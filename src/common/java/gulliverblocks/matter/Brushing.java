package gulliverblocks.matter;

import gulliverblocks.api.Bodies;
import gulliverblocks.hands.Hands;
import gulliverblocks.lattice.LatticeEffects;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Brushing suspicious sand and gravel of any scale (D399, D533). A brush works over many ticks, and each tick vanilla
 * looks for its block with a ray of its own in the world, where a scaled block is only a marker. The lattice level the
 * brush was started in is remembered: the next ticks run vanilla's brushing with the player framed there, so the
 * dusting, the sound, the wear and the find (at its scale) are vanilla's. The client draws the dust at the block's size.
 */
public final class Brushing {
    private Brushing() {}

    /** The client's tick of a brush: true when the local player brushes a scaled block (ClientBrushing). */
    public interface Client {
        boolean tick(BrushItem item, LivingEntity user, int remaining);
    }

    public static volatile @Nullable Client client;

    /** Server thread: the lattice level each brushing player started in. */
    private static final Map<ServerPlayer, LatticeLevel> SESSIONS = new WeakHashMap<>();

    /** {@code BrushItem.useOn} ran: in a lattice level (ItemUse.useOn frames the player there) or in the world. */
    public static void used(@Nullable Entity user) {
        if (!(user instanceof ServerPlayer p)) return;
        if (p.level() instanceof LatticeLevel l) SESSIONS.put(p, l);
        else SESSIONS.remove(p);
    }

    /** The brush's reach in the units of the level the user is in: vanilla's is in world blocks (as ItemUse's reach). */
    public static double range(Entity user, double range) {
        if (!(user.level() instanceof LatticeLevel l)) return range;
        Double test = user instanceof LivingEntity body ? Bodies.testSize(body) : null;
        return range * Math.scalb(test == null ? 1.0D : test, -l.lattice());
    }

    /** {@code BrushItem.onUseTick}: true when the tick was a scaled block's and vanilla's own must not run. */
    public static boolean tick(BrushItem item, Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (level.isClientSide()) {
            Client c = client;
            return c != null && c.tick(item, user, remaining);
        }
        if (!(user instanceof ServerPlayer p) || level instanceof LatticeLevel) return false;
        LatticeLevel l = SESSIONS.get(p);
        if (l == null) return false;
        if (l.parent() != level) {
            SESSIONS.remove(p);
            return false;
        }
        // the client predicts none of it: the user hears its brush too (D324)
        boolean ran = LatticeEffects.unpredicted(p, () -> Hands.framed(p, l, () -> {
            item.onUseTick(l, p, stack, remaining);
            return true;
        }, false));
        if (!ran) p.releaseUsingItem();
        return true;
    }
}
