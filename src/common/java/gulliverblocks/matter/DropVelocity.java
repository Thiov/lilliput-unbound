package gulliverblocks.matter;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * How fast a dropped item leaves its dropper (round 12, D436; owner's play-test 8: "a 1/8 cow's 1/8 beef jumps eight
 * times too high for its size").
 *
 * <p>A scaled item entity moves in its lattice's Scale Frame (D110, D111), where vanilla's spawn speed in world units
 * is 2^-k times too fast: a 1/8 beef popped at vanilla's 0.2 up rose like a normal item thrown at 1.6. So a new item
 * entity's velocity is vanilla's times {@code min(2^k, dropper size)}: vanilla's speed in the units of the smaller of
 * the item and what drops it. A 1/8 cow's 1/8 beef and a normal chest's 1/8 contents pop at vanilla's x 1/8 (vanilla
 * in the item's own blocks); a 1/8 body tossing a normal item (it may hold one, D310: "works at ratio 1") throws it
 * as it throws its own, at vanilla's x 1/8; a 2x cow's 2x beef pops at vanilla's x 2; whatever has no dropper (a
 * world block, a world container) counts as normal-sized.
 *
 * <p>Where: every item entity added to the world (ServerLevel.addFreshEntity, MixinServerLevelCarry) gets the factor
 * once, after Carry's restamp (D247), so the factor reads the item's final scale. The dropper is known where vanilla
 * drops for an entity (spawnAtLocation, a body's hand drop and spill, a thrown gift, a container vehicle's contents):
 * those wrap their work in {@link #begin}/{@link #end}, and an item constructed meanwhile remembers the dropper's size
 * (also when NeoForge captures it and adds it later). Items exported from a lattice level (8.1) and a fishing catch
 * already fly at their units' speed: they are {@link #settled}. A velocity a caller adds after the item entered the
 * world, before the dropper's work ends (a sheep's wool spread), is scaled at {@link #end}. Fixed offsets vanilla gives
 * from a body's feet (a sheep's wool 1 block up, a copper golem's flower 1.5 up, a hand 0.3 below the eyes) are
 * counted in the body's units ({@link #offset}).
 */
public final class DropVelocity {
    /** One dropper at work: its size, whether vanilla's fixed offsets of its drops are in its units, what it added. */
    private static final class Work {
        final @Nullable Entity dropper;
        final double size;
        final boolean constants, hand;
        final List<Object[]> added = new ArrayList<>(0);

        Work(@Nullable Entity dropper, boolean constants, boolean hand) {
            this.dropper = dropper;
            double s = dropper == null ? 1.0D : Bodies.size(dropper);
            this.size = s > 0.0D && Double.isFinite(s) ? s : 1.0D;
            this.constants = constants;
            this.hand = hand;
        }
    }

    private static final ThreadLocal<ArrayDeque<Work>> WORK = ThreadLocal.withInitial(ArrayDeque::new);
    /** Item entities made while a dropper was at work: the dropper's size (server thread only). */
    private static final Map<Entity, Double> MADE_BY = new WeakHashMap<>();
    /** Item entities whose velocity is already right (exported, a fishing catch). */
    private static final Map<Entity, Boolean> SETTLED = new WeakHashMap<>();

    private DropVelocity() {}

    /** A dropper starts work (its drops count from its size). */
    public static void begin(@Nullable Entity dropper) {
        begin(dropper, false);
    }

    /** A dropper starts work; {@code constants}: vanilla's fixed offsets of its drops are in its units (a sheep's shearing). */
    public static void begin(@Nullable Entity dropper, boolean constants) {
        push(new Work(dropper, constants, false));
    }

    /** A body throws from its hand (BehaviorUtils.throwItem): what it adds leaves the hand below its eyes in its units. */
    public static void beginHand(Entity thrower) {
        push(new Work(thrower, false, true));
    }

    private static void push(Work w) {
        ArrayDeque<Work> d = WORK.get();
        if (d.size() > 16) d.clear(); // a leaked frame (an exception between begin and end) must not stick
        d.push(w);
    }

    /** The dropper's work ends: what a caller added to a drop's velocity since it entered the world is scaled too. */
    public static void end() {
        ArrayDeque<Work> d = WORK.get();
        if (d.isEmpty()) return;
        Work w = d.pop();
        for (Object[] a : w.added) {
            ItemEntity item = (ItemEntity) a[0];
            Vec3 at = (Vec3) a[1];
            double f = (Double) a[2];
            Vec3 v = item.getDeltaMovement();
            if (!item.isRemoved() && !v.equals(at)) item.setDeltaMovement(at.add(v.subtract(at).scale(f)));
        }
    }

    /** ItemEntity's constructor: an item made while a dropper is at work remembers its size. */
    public static void made(Entity item) {
        ArrayDeque<Work> d = WORK.get();
        if (d.isEmpty() || item.level() == null || item.level().isClientSide()) return;
        MADE_BY.put(item, d.peek().size);
    }

    /** This item entity's velocity is already its units' (an export from a lattice level, a fishing catch). */
    public static void settled(Entity item) {
        SETTLED.put(item, Boolean.TRUE);
    }

    /** The factor for a new item entity of lattice k dropped by a body of this size: min(2^k, size). */
    public static double factor(int k, double dropperSize) {
        return Math.min(Math.scalb(1.0D, k), dropperSize);
    }

    /** ServerLevel.addFreshEntity, before the entity is added and after Carry's restamp. */
    public static void onAdd(Level level, Entity e) {
        if (!(e instanceof ItemEntity item) || level.isClientSide() || level instanceof LatticeLevel) return;
        Double by = MADE_BY.remove(item);
        if (SETTLED.remove(item) != null) return;
        ArrayDeque<Work> d = WORK.get();
        Work top = d.peek();
        if (by != null && top != null && top.hand && top.dropper != null) item.setPos(item.getX(), handY(top.dropper, item.getY()), item.getZ());
        double f = factor(ItemScale.of(item.getItem()), by == null ? 1.0D : by);
        if (f == 1.0D) return;
        item.setDeltaMovement(item.getDeltaMovement().scale(f));
        if (!d.isEmpty()) d.peekLast().added.add(new Object[]{item, item.getDeltaMovement(), f});
    }

    /**
     * A fixed offset vanilla gives a drop from a body's feet, in the body's units when the work going on is that body's
     * and counts its constants (a sheep's wool, a copper golem's flower): spawnAtLocation's offset argument.
     */
    public static Vec3 offset(Entity dropper, Vec3 offset) {
        for (Work w : WORK.get()) {
            if (w.dropper == dropper && w.constants) return w.size == 1.0D ? offset : offset.scale(w.size);
        }
        return offset;
    }

    /** A hand's height below the eyes ({@code eyeY - y}), in the body's units: the y a drop leaves the hand at. */
    public static double handY(Entity body, double y) {
        double s = Bodies.size(body);
        if (!(s > 0.0D) || s == 1.0D) return y;
        double eye = body.getEyeY();
        return eye - (eye - y) * s;
    }
}
