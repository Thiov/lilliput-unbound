package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.matter.EntityItems;
import gulliverblocks.matter.Exporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;

/**
 * Breeding at scale (round 12, owner's play-test 8; D434, D435).
 *
 * <p>A scaled animal is a world entity whose size is a lattice size (its home lattice's, through Gulliver or the
 * self-test; D71, D341). Its lattice for breeding is the one its loot has (D341): the lattice of its size when that
 * is a lattice size, else 0 (Gulliver's sizes between lattices are Gulliver's business). Parents of different lattices
 * don't mate ({@code canMate}, every override: the 1/8 cow is to a normal one what a cow is to a pig in vanilla), so a
 * baby always has its parents' lattice: what is born while parents breed (vanilla's breeding, a fox's, a villagers'
 * birth, a spawn egg used on a mob) is made matter of that lattice when it enters the world: a body gets the home tag
 * and the size (as an exported body, D378's {@code bodyOfLattice}), an item (a sniffer's egg) the stamp. A spawn egg
 * used on a mob makes its baby of the egg's lattice, as the egg is its matter (D340).
 *
 * <p>Distances an animal measures while breeding (its partner search, how close it must come) count in its size
 * (D435), as melee reach does (D404).
 */
public final class Breeding {
    private static final ThreadLocal<ArrayDeque<Integer>> AT = ThreadLocal.withInitial(ArrayDeque::new);

    private Breeding() {}

    /** The lattice a body breeds at: its size's when that is a lattice size (as its loot, D341), else 0. */
    public static int lattice(@Nullable Entity e) {
        return e instanceof LivingEntity l ? EntityItems.lootLattice(l) : 0;
    }

    /** Whether two animals may mate: only within one lattice (D434). */
    public static boolean mayMate(Entity a, Entity b) {
        return lattice(a) == lattice(b);
    }

    /** Parents start breeding: what is born meanwhile is of their lattice (the smaller one's, should they differ). */
    public static void beginParents(@Nullable Entity a, @Nullable Entity b) {
        int ka = lattice(a), kb = b == null ? ka : lattice(b);
        begin(Math.min(ka, kb));
    }

    /** Something starts making a baby of lattice k (a spawn egg on a mob: the egg's lattice). */
    public static void begin(int k) {
        ArrayDeque<Integer> d = AT.get();
        if (d.size() > 16) d.clear(); // a leaked frame must not stick
        d.push(k);
    }

    public static void end() {
        ArrayDeque<Integer> d = AT.get();
        if (!d.isEmpty()) d.pop();
    }

    /** ServerLevel.addFreshEntity, before anything else looks at the entity (MixinServerLevelCarry). */
    public static void onAdd(Level level, Entity e) {
        ArrayDeque<Integer> d = AT.get();
        if (d.isEmpty() || level.isClientSide() || level instanceof LatticeLevel) return;
        int k = d.peek();
        if (k == 0) return;
        if (e instanceof LivingEntity body) {
            if (body instanceof Player || Exporter.home(body) != 0 || lattice(body) != 0) return;
            Exporter.bodyOfLattice(body, k);
            body.refreshDimensions();
        } else if (e instanceof ItemEntity item && !item.getItem().isEmpty() && ItemScale.of(item.getItem()) == 0) {
            item.setItem(ItemScale.with(item.getItem(), k));
        }
    }

    /** A distance an animal measures while breeding, in its size (D435): vanilla's d x its size. */
    public static double reach(Entity animal, double d) {
        double s = Bodies.size(animal);
        return s > 0.0D && s != 1.0D && Double.isFinite(s) ? d * s : d;
    }

    /** A whole-block distance (a walk target's "close enough"), in the animal's size, rounded. */
    public static int reach(Entity animal, int d) {
        double s = Bodies.size(animal);
        return s > 0.0D && s != 1.0D && Double.isFinite(s) ? (int) Math.max(0L, Math.round(d * s)) : d;
    }
}
