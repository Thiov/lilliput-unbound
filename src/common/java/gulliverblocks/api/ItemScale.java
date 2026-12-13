package gulliverblocks.api;

import gulliverblocks.init.GBComponents;
import net.minecraft.world.item.ItemStack;

/**
 * The scale of an item (DESIGN.md 10.1): data component
 * {@code lilliput_unbound:scale}, the lattice k (absent = 0, a normal item).
 * Every system that stamps, strips or reads item scales goes through here
 * (P6 owns the laws, boundary stamping and recipes; P5's export stamps drops).
 */
public final class ItemScale {
    private ItemScale() {}

    /** Lattice of an item: 0 for normal items, -3 for 1/8, 3 for 8x. */
    public static int of(ItemStack stack) {
        if (stack.isEmpty() || GBComponents.SCALE == null) return 0;
        Integer k = stack.get(GBComponents.SCALE);
        return k == null ? 0 : k;
    }

    /** The same stack (copied) at lattice k; k = 0 removes the component. */
    public static ItemStack with(ItemStack stack, int k) {
        ItemStack out = stack.copy();
        if (k == 0) out.remove(GBComponents.SCALE);
        else out.set(GBComponents.SCALE, k);
        return out;
    }

    /** Edge length of the item's scale in world blocks (2^k). */
    public static double size(ItemStack stack) {
        return Math.scalb(1.0D, of(stack));
    }
}
