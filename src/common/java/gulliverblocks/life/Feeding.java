package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Feeding across scales (round 13, D515): an animal eats food of its own size or bigger. Food smaller than the animal is
 * no food to it: it doesn't fall in love, grow, get tamed or heal, nothing is used up and nothing else happens either (a
 * crumb held to a horse doesn't mount it). The rule needs only the animal's size and the item's scale, which both sides
 * know, so the client predicts the refusal.
 */
public final class Feeding {
    private Feeding() {}

    /**
     * Whether food of this stack's scale is smaller than the animal: 2^k below its size, and below the lattice of its
     * size (a Gulliver animal between lattices, whose produce is normal matter, D341, still eats normal food).
     */
    public static boolean tooSmall(Entity animal, ItemStack food) {
        if (food.isEmpty()) return false;
        double size = Bodies.size(animal);
        if (!(size > 0.0D) || Double.isInfinite(size)) return false;
        int k = ItemScale.of(food);
        if (Math.scalb(1.0D, k) >= size - 1.0E-3D) return false;
        double l = Math.log(size) / Math.log(2.0D);
        int own = (int) Math.round(l);
        if (Math.abs(l - own) > 1.0E-3D) own = 0;
        return k < own;
    }

    /** Whether using this stack on the mob is feeding it, and the food is too small for it. */
    public static boolean refuses(Mob mob, ItemStack stack) {
        return tooSmall(mob, stack) && eats(mob, stack);
    }

    /** What a lure in a hand is to this animal: nothing when it is smaller than the animal (it follows only food it takes). */
    public static ItemStack lure(Mob mob, ItemStack held) {
        return tooSmall(mob, held) ? ItemStack.EMPTY : held;
    }

    /** Whether the mob takes this item as food: its breeding food, and what vanilla feeds it outside {@code isFood}. */
    private static boolean eats(Mob mob, ItemStack s) {
        if (mob instanceof Animal a && a.isFood(s)) return true;
        var type = mob.getType();
        if (type == EntityTypes.WOLF) return s.is(Items.BONE);
        if (type == EntityTypes.PARROT) return parrotFood(s);
        if (type == EntityTypes.DOLPHIN) return s.is(ItemTags.FISHES);
        if (type == EntityTypes.TADPOLE) return s.is(Items.SLIME_BALL);
        if (type == EntityTypes.ZOMBIE_VILLAGER) return s.is(Items.GOLDEN_APPLE);
        if (type == EntityTypes.MOOSHROOM) return net.minecraft.world.level.block.SuspiciousEffectHolder.tryGet(s.getItem()) != null;
        return false;
    }

    private static boolean parrotFood(ItemStack s) {
        //#if MC >= 1.20.5
        return s.is(ItemTags.PARROT_FOOD) || s.is(ItemTags.PARROT_POISONOUS_FOOD);
        //#else
        //$$ return s.is(Items.WHEAT_SEEDS) || s.is(Items.MELON_SEEDS) || s.is(Items.PUMPKIN_SEEDS) || s.is(Items.BEETROOT_SEEDS)
        //$$         || s.is(Items.TORCHFLOWER_SEEDS) || s.is(Items.PITCHER_POD) || s.is(Items.COOKIE);
        //#endif
    }
}
