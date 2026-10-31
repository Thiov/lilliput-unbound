package gulliverblocks.item;

import gulliverblocks.GBConfig;
import gulliverblocks.api.ItemScale;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The Gulliver Press's conversion (DESIGN.md 11.4): 1 item of lattice k is
 * 8 items of lattice k - 1 and back, at constant volume, for any item.
 * Every component but the scale is kept (enchantments, names, contents);
 * tools keep their relative durability, which is their damage value
 * because every scale keeps vanilla's max damage. Outputs above a stack
 * are split over several stacks.
 */
public final class Press {
    private Press() {}

    /** Whether one step down from lattice k is enabled. */
    public static boolean canShrink(ItemStack stack) {
        return !stack.isEmpty() && ItemScale.of(stack) - 1 >= GBConfig.INSTANCE.minLattice;
    }

    /** Whether one step up from lattice k is enabled. */
    public static boolean canGrow(ItemStack stack) {
        return !stack.isEmpty() && ItemScale.of(stack) + 1 <= GBConfig.INSTANCE.maxLattice;
    }

    /** One item of {@code stack} (its count is ignored) as 8 items one lattice smaller, in as many stacks as needed. */
    public static List<ItemStack> shrink(ItemStack stack) {
        ItemStack one = ItemScale.with(stack, ItemScale.of(stack) - 1);
        one.setCount(1);
        return split(one, 8);
    }

    /**
     * Eight items of one lattice (the same item and components, in any
     * number of stacks) as one item a lattice bigger; damaged tools average
     * their damage (the same total wear). Null when the 8 don't match.
     */
    public static ItemStack grow(List<ItemStack> eight) {
        int total = 0;
        long damage = 0;
        ItemStack first = ItemStack.EMPTY;
        for (ItemStack s : eight) {
            if (s.isEmpty()) continue;
            if (first.isEmpty()) first = s;
            else if (!same(first, s)) return null;
            total += s.getCount();
            damage += (long) s.getDamageValue() * s.getCount();
        }
        if (total != 8) return null;
        ItemStack out = ItemScale.with(first, ItemScale.of(first) + 1);
        out.setCount(1);
        if (out.isDamageableItem()) out.setDamageValue((int) Math.round(damage / 8.0D));
        return out;
    }

    /** Same item and components, except damage (tools of one kind combine). */
    private static boolean same(ItemStack a, ItemStack b) {
        if (a.isDamageableItem() && b.isDamageableItem()) {
            ItemStack x = a.copyWithCount(1), y = b.copyWithCount(1);
            x.setDamageValue(0);
            y.setDamageValue(0);
            return ItemStack.isSameItemSameComponents(x, y);
        }
        return ItemStack.isSameItemSameComponents(a, b);
    }

    private static List<ItemStack> split(ItemStack one, int count) {
        List<ItemStack> out = new ArrayList<>();
        int max = Math.max(1, one.getMaxStackSize());
        while (count > 0) {
            int n = Math.min(max, count);
            out.add(one.copyWithCount(n));
            count -= n;
        }
        return out;
    }
}
