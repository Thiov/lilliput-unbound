package gulliverblocks.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Containers of things and other places where items of two scales meet
 * (DESIGN.md 10.2, 10.4, 12.3; round 3, D156-D158).
 *
 * A bundle holds items of exactly its own scale and stores them without the
 * scale component (the bundle defines it), the boundary rule of block
 * entities (11.2, D29): stripped on the way in, stamped on the way out. So a
 * pressed bundle (1 into 8 one lattice smaller, every component kept) still
 * holds the same matter. Shulker box items get the same from their block
 * entity (the lattice they stand in is their scale); what spills when a
 * container item is destroyed is stamped with the container's scale.
 */
public final class Containers {
    private Containers() {}

    /** The scale of the bundle whose contents are being changed on this thread, or null. */
    private static final ThreadLocal<Integer> BUNDLE = new ThreadLocal<>();

    /** A bundle operation of vanilla's starts (BundleItem's click, drop and use handlers). */
    public static void bundleStart(ItemStack bundle) {
        BUNDLE.set(ItemScale.of(bundle));
    }

    public static void bundleEnd() {
        BUNDLE.remove();
    }

    /** The scale items must have to go into the bundle at hand; null outside a bundle operation. */
    public static @Nullable Integer bundleScale() {
        return BUNDLE.get();
    }

    /** May this stack go into the bundle at hand? (Always outside a bundle operation.) */
    public static boolean bundleTakes(ItemStack stack) {
        Integer k = BUNDLE.get();
        return k == null || stack.isEmpty() || ItemScale.of(stack) == k;
    }

    /** Going in: the scale component comes off the stack itself (what is not inserted is stamped again by {@link #bundleLeft}). */
    public static void bundleStrip(ItemStack stack) {
        Integer k = BUNDLE.get();
        if (k != null && k != 0 && !stack.isEmpty()) stack.remove(GBComponents.SCALE);
    }

    /** What didn't fit keeps its scale. */
    public static void bundleLeft(ItemStack stack) {
        Integer k = BUNDLE.get();
        if (k != null && k != 0 && !stack.isEmpty()) stack.set(GBComponents.SCALE, k);
    }

    /** Coming out: stamped with the bundle's scale. */
    public static @Nullable ItemStack bundleOut(@Nullable ItemStack stack) {
        Integer k = BUNDLE.get();
        if (k == null || k == 0 || stack == null || stack.isEmpty()) return stack;
        return ItemScale.with(stack, k);
    }

    /** Whether all non-empty stacks have one scale (stations without recipes: loom, grindstone, cartography table, anvil). */
    public static boolean oneScale(ItemStack... stacks) {
        int k = Integer.MIN_VALUE;
        for (ItemStack s : stacks) {
            if (s.isEmpty()) continue;
            int ks = ItemScale.of(s);
            if (k == Integer.MIN_VALUE) k = ks;
            else if (k != ks) return false;
        }
        return true;
    }

    /**
     * The ammo window (10.2): ammo must be within one lattice of its
     * launcher. {@code found} is what vanilla picked; when it doesn't fit,
     * the first fitting ammo in vanilla's order (hands, then inventory), and
     * in creative an arrow of the launcher's scale.
     */
    public static ItemStack ammo(Player player, ItemStack weapon, ItemStack found) {
        if (!(weapon.getItem() instanceof ProjectileWeaponItem launcher)) return found;
        int kw = ItemScale.of(weapon);
        if (found.isEmpty() || HandlingLaw.ammoFits(ItemScale.of(found), kw)) return found;
        Predicate<ItemStack> fits = s -> HandlingLaw.ammoFits(ItemScale.of(s), kw);
        ItemStack held = ProjectileWeaponItem.getHeldProjectile(player, launcher.getSupportedHeldProjectiles().and(fits));
        if (!held.isEmpty()) return held;
        Predicate<ItemStack> all = launcher.getAllSupportedProjectiles().and(fits);
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (all.test(s)) return s;
        }
        return player.hasInfiniteMaterials() ? ItemScale.with(new ItemStack(Items.ARROW), kw) : ItemStack.EMPTY;
    }

    /**
     * A grindstone's experience for an item of lattice k at a station in
     * {@code level} (round 4, D213): XP is volume (8.1, D72), so the vanilla
     * amount x 8^(k - j) for a station of lattice j, rounded stochastically;
     * the orb's export out of lattice j multiplies by 8^j.
     */
    public static int grindstoneXp(int amount, int itemLattice, net.minecraft.world.level.Level level) {
        int d = itemLattice - Boundary.latticeOf(level);
        if (d == 0 || amount <= 0) return amount;
        double v = Math.scalb((double) amount, 3 * d);
        int whole = (int) Math.min(Integer.MAX_VALUE, Math.floor(v));
        return whole + (level.getRandom().nextDouble() < v - whole ? 1 : 0);
    }
}
