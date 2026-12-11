package gulliverblocks.matter;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;

/**
 * What a body carries away (DESIGN.md 24.2, D247, D307, D318): items a body's
 * own action produces (a block it takes whole, a mob it kills, a mob it
 * shears) that it couldn't hold come out at the biggest size it can, count
 * unchanged: up to 8 times its size they stay as they are (a tiny breaking a
 * normal dirt gets a normal dirt, as with Gulliver alone), bigger ones come
 * out at 8 times its size, rounded down to a lattice (a 1/8 body taking a 2x
 * dirt whole gets a normal one, a 1/2 body an 8x one as a 4x one).
 *
 * The body is set for the duration of the action ({@link #begin}/{@link #end},
 * mixins on the player's block breaking, a mob's death and a player's use on
 * a mob; lattice actions in Hands). An item entering the world meanwhile is
 * restamped at once; one spawned inside a lattice level is tagged and
 * stamped when it is exported (Exporter), since items in a lattice carry no
 * scale (D29).
 */
public final class Carry {
    /** Entity tag of an item made in a lattice level for a body of lattice n: {@code gulliver_blocks.carry<n>}. */
    public static final String TAG = "gulliver_blocks.carry";
    /** No body (a nested action without one, e.g. a mob dying with no killer inside a player's action). */
    private static final Object NONE = new Object();
    private static final ThreadLocal<ArrayDeque<Object>> BODIES = ThreadLocal.withInitial(ArrayDeque::new);

    private Carry() {}

    public static void begin(@Nullable Entity body) {
        ArrayDeque<Object> d = BODIES.get();
        if (d.size() > 16) d.clear(); // a leaked frame (an exception between begin and end) must not stick
        d.push(body == null ? NONE : body);
    }

    public static void end() {
        ArrayDeque<Object> d = BODIES.get();
        if (!d.isEmpty()) d.pop();
    }

    private static @Nullable Entity body() {
        ArrayDeque<Object> d = BODIES.get();
        return d.isEmpty() || !(d.peek() instanceof Entity e) ? null : e;
    }

    /**
     * The lattice a body of this size carries an item of lattice {@code k} at: {@code k} when it can hold it
     * (up to 8 times its size, D310), else the biggest lattice it can hold (D318, D307 generalised: a 1/8 body
     * gets a normal item, a 1/2 body a 4x one, a normal body an 8x one), within the enabled lattices.
     */
    public static int carriedLattice(int k, double bodySize) {
        if (bodySize <= 0.0D || gulliverblocks.item.HandlingLaw.holds(Math.scalb(1.0D, k), bodySize)) return k;
        int to = Math.min(k, gulliverblocks.item.HandlingLaw.largestHeld(bodySize));
        return Math.max(gulliverblocks.GBConfig.INSTANCE.minLattice, Math.min(gulliverblocks.GBConfig.INSTANCE.maxLattice, to));
    }

    /** ServerLevel.addFreshEntity, before the entity is added (MixinServerLevelCarry). */
    public static void onSpawn(Level level, Entity e) {
        if (!(e instanceof ItemEntity item)) return;
        Entity body = body();
        if (body == null) return;
        double size = Bodies.size(body);
        if (level instanceof LatticeLevel l) {
            int to = carriedLattice(l.lattice(), size);
            if (to != l.lattice()) item.addTag(TAG + to);
            return;
        }
        ItemStack stack = item.getItem();
        int k = ItemScale.of(stack);
        int to = carriedLattice(k, size);
        if (to == k) return;
        item.setItem(ItemScale.with(stack, to));
        // Vanilla popped it with a normal item's speed: a 1/8 item moves in its frame (D110), where that speed
        // would be 8x too fast, so it is scaled with the item (as an item exported from a lattice, 8.1).
        item.setDeltaMovement(item.getDeltaMovement().scale(Math.scalb(1.0D, to - k)));
    }

    /** The lattice an exported item made for a body is stamped with (its carry tag), or {@code k}. */
    public static int exportLattice(ItemEntity item, int k) {
        for (String t : item.entityTags()) {
            if (t.startsWith(TAG)) {
                try {
                    return Integer.parseInt(t.substring(TAG.length()));
                } catch (NumberFormatException ignored) {
                    return k;
                }
            }
        }
        return k;
    }
}
