package gulliverblocks.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmithingRecipeInput;

import java.util.ArrayList;
import java.util.List;

/**
 * Same scale in, same scale out (DESIGN.md 11.1): the recipe input given to
 * {@code RecipeManager.getRecipeFor} is presented without the scale when all
 * its ingredients share one scale, and matches nothing when scales are
 * mixed; results and remainders are stamped with that scale. Block entities
 * inside lattices need none of this (their items are unstamped, D29), so
 * this serves the 2x2 grid and stations without a block entity.
 */
public final class ScaledRecipes {
    /** The scale of a mixed input. */
    public static final int MIXED = Integer.MIN_VALUE;

    private ScaledRecipes() {}

    /** The common scale of the non-empty ingredients (0 when empty), or {@link #MIXED}. */
    public static int scaleOf(RecipeInput input) {
        int k = 0;
        boolean any = false;
        for (int i = 0; i < input.size(); i++) {
            ItemStack s = input.getItem(i);
            if (s.isEmpty()) continue;
            int ks = ItemScale.of(s);
            if (!any) {
                k = ks;
                any = true;
            } else if (ks != k) {
                return MIXED;
            }
        }
        return k;
    }

    /** The input without scale components, for one-scale inputs of the vanilla input types; others unchanged. */
    @SuppressWarnings("unchecked")
    public static <I extends RecipeInput> I strip(I input) {
        int k = scaleOf(input);
        if (k == 0 || k == MIXED) return input;
        if (input instanceof CraftingInput c) {
            List<ItemStack> items = new ArrayList<>(c.size());
            for (ItemStack s : c.items()) items.add(Boundary.in(s));
            return (I) CraftingInput.of(c.width(), c.height(), items);
        }
        if (input instanceof SingleRecipeInput s) return (I) new SingleRecipeInput(Boundary.in(s.item()));
        if (input instanceof SmithingRecipeInput s) {
            return (I) new SmithingRecipeInput(Boundary.in(s.template()), Boundary.in(s.base()), Boundary.in(s.addition()));
        }
        return input;
    }

    /** A result at scale k (k = 0 or mixed: unchanged). */
    public static ItemStack stamp(int k, ItemStack result) {
        if (k == 0 || k == MIXED || result.isEmpty()) return result;
        return ItemScale.with(result, k);
    }

    /** Remainders (buckets, bottles) keep the input's scale. */
    public static void stampAll(int k, NonNullList<ItemStack> items) {
        if (k == 0 || k == MIXED) return;
        for (int i = 0; i < items.size(); i++) items.set(i, stamp(k, items.get(i)));
    }
}
