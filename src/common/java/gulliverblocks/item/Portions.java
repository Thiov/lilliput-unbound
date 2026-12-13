package gulliverblocks.item;

import gulliverblocks.init.GBComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/**
 * Food and potions at scale (DESIGN.md 10.3): a bite takes
 * {@code min(portion, 1/D)} of the item (D = r^3) and gives the vanilla
 * effect times {@code taken * D}; what is left stays in the item as the
 * {@code lilliput_unbound:portion} component. The bite in progress is kept
 * per thread (client and integrated server both consume).
 */
public final class Portions {
    private static final double EPS = 1e-6;

    /** The bite being consumed, or null for a vanilla bite. */
    private static final ThreadLocal<Bite> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<LivingEntity> EATER = new ThreadLocal<>();

    /** taken = share of the item eaten now; effect = vanilla effect multiplier; left = portion afterwards. */
    public record Bite(double taken, double effect, double left) {
        public boolean whole() {
            return effect >= 1.0D - EPS;
        }
    }

    private Portions() {}

    public static float portion(ItemStack stack) {
        Float p = GBComponents.PORTION == null ? null : stack.get(GBComponents.PORTION);
        return p == null ? 1.0F : p;
    }

    /** The bite this user takes of this stack; null when it is exactly vanilla. */
    public static Bite bite(LivingEntity user, ItemStack stack) {
        double r = ItemLaws.ratio(user, stack);
        double portion = portion(stack);
        if (r == 1.0D && portion >= 1.0D) return null;
        double dose = HandlingLaw.dose(r);
        double taken = HandlingLaw.bite(portion, dose);
        return new Bite(taken, taken * dose, portion - taken);
    }

    /** Called at the start of a consumption; returns the bite (also kept as {@link #current()}). */
    public static Bite begin(LivingEntity user, ItemStack stack) {
        Bite b = bite(user, stack);
        CURRENT.set(b);
        EATER.set(user);
        return b;
    }

    public static Bite current() {
        return CURRENT.get();
    }
    //#if MC < 1.21.2
    //$$
    //$$ private static final ThreadLocal<Integer> REMAINDER = ThreadLocal.withInitial(() -> 0);
    //$$ private static final ThreadLocal<Boolean> KEPT = ThreadLocal.withInitial(() -> false);
    //$$
    //$$ /** Before 1.21.2: the item being consumed now was not used up (a portion is left): it stays, no container comes out. */
    //$$ public static void kept(boolean kept) {
    //$$     KEPT.set(kept);
    //$$ }
    //$$
    //$$ public static boolean kept() {
    //$$     return KEPT.get();
    //$$ }
    //$$
    //$$ /**
    //$$  * Before 1.21.2 (D451): the scale of the item being consumed now, for the container it leaves (set at the start of
    //$$  * finishUsingItem, 0 after); returns the previous value.
    //$$  */
    //$$ public static int remainderScale(int k) {
    //$$     int before = REMAINDER.get();
    //$$     REMAINDER.set(k);
    //$$     return before;
    //$$ }
    //$$
    //$$ /** A bowl, bottle or bucket an item being consumed now puts into the inventory: of the consumed item's scale. */
    //$$ public static net.minecraft.world.item.ItemStack remainder(net.minecraft.world.item.ItemStack stack) {
    //$$     int k = REMAINDER.get();
    //$$     if (k == 0 || !isRemainder(stack) || gulliverblocks.api.ItemScale.of(stack) != 0) return stack;
    //$$     return gulliverblocks.api.ItemScale.with(stack, k);
    //$$ }
    //$$
    //$$ public static boolean isRemainder(net.minecraft.world.item.ItemStack stack) {
    //$$     return stack.is(net.minecraft.world.item.Items.BOWL) || stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE)
    //$$             || stack.is(net.minecraft.world.item.Items.BUCKET);
    //$$ }
    //#endif

    public static void end() {
        CURRENT.remove();
        EATER.remove();
    }

    //#if MC >= 1.20.5
    /** The food the current bite gives: nutrition (stochastically rounded) and saturation times the effect. */
    public static FoodProperties food(FoodProperties food) {
        Bite b = CURRENT.get();
        LivingEntity user = EATER.get();
        if (b == null || user == null) return food;
        int nutrition = HandlingLaw.stochastic(food.nutrition() * b.effect(), () -> user.getRandom().nextDouble());
        float saturation = (float) (food.saturation() * b.effect());
        //#if MC >= 1.21.2
        return new FoodProperties(nutrition, saturation, food.canAlwaysEat());
        //#else
        //$$ return new FoodProperties(nutrition, saturation, food.canAlwaysEat(), food.eatSeconds(), food.usingConvertsTo(), food.effects());
        //#endif
    }
    //#else
    //$$ /** Feeds the food data the current bite's share (before 1.20.5 a food's saturation is a factor of its nutrition). */
    //$$ public static void feed(net.minecraft.world.food.FoodData data, FoodProperties food) {
    //$$     Bite b = CURRENT.get();
    //$$     LivingEntity user = EATER.get();
    //$$     if (b == null || user == null) {
    //$$         data.eat(food.getNutrition(), food.getSaturationModifier());
    //$$         return;
    //$$     }
    //$$     data.eat(HandlingLaw.stochastic(food.getNutrition() * b.effect(), () -> user.getRandom().nextDouble()), 0.0F);
    //$$     float saturation = (float) (food.getNutrition() * food.getSaturationModifier() * 2.0F * b.effect());
    //$$     data.setSaturation(Math.min(data.getSaturationLevel() + saturation, data.getFoodLevel()));
    //$$ }
    //#endif

    /** Potion duration multiplier of the current bite (amplifier unchanged: same concentration). */
    public static float duration(float scale) {
        Bite b = CURRENT.get();
        return b == null ? scale : (float) (scale * b.effect());
    }

    /**
     * The end of a bite: when something is left the item stays (with the
     * rest as its portion), else one item is consumed as vanilla and the
     * next one in the stack is whole.
     * @return whether vanilla should consume one item
     */
    public static boolean finish(ItemStack stack) {
        Bite b = CURRENT.get();
        if (b == null) return true;
        if (b.left() > EPS) {
            stack.set(GBComponents.PORTION, (float) b.left());
            return false;
        }
        stack.remove(GBComponents.PORTION);
        return true;
    }
}
