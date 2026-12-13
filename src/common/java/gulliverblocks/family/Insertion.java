package gulliverblocks.family;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBComponents;
import gulliverblocks.item.Boundary;
import gulliverblocks.item.HandlingLaw;
import gulliverblocks.item.ItemLaws;
import gulliverblocks.item.WandItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
//#if MC >= 1.21.2
import net.minecraft.world.level.block.ShelfBlock;
//#else
//$$
//#endif
//#if MC >= 1.20.5
import net.minecraft.world.level.block.VaultBlock;
//#endif
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Right-click insertion keeps scale (R7, D365, D366). A block whose use moves the held item's matter into it (a disc
 * into a jukebox, a book onto a lectern or into a chiseled bookshelf, anything into a decorated pot or shelf, food onto a
 * campfire, a plant into a flower pot, compost, glowstone into a respawn anchor, buckets and bottles into a cauldron, a
 * bottle into a beehive, a key into a vault, a candle onto a cake) takes only items of its own lattice: any other item
 * is refused and the block is used as with an empty hand (as D314 does for a too-big item), so a normal disc never
 * becomes a 1/8 one inside a 1/8 jukebox. Tools act through the item's own {@code useOn}, which stays.
 *
 * What a lattice block hands back to the player (a filled bucket, a honey bottle, a taken book or plant, a shelf's
 * item) is matter of the block's lattice: during a framed block use ({@link #use}) every stack the player's inventory
 * receives unstamped is stamped with that lattice, and the accepted held stack is stripped for the call (block
 * entities keep items without the component, D29) and stamped again if it is still the player's afterwards. Things
 * the block drops come out of its lattice as item entities and are stamped by the export (8.1). The lectern's "take
 * book" button runs later, outside the use: its menu remembers the lattice it was opened in.
 *
 * A cake's slice feeds by the portion law (10.3): the vanilla food times {@code HandlingLaw.dose} of the effective
 * ratio (D310), so a normal body gets 1/512 of a slice from a 1/8 cake and a 1/8 body a whole slice's worth.
 */
public final class Insertion {
    private Insertion() {}

    /** One framed block use in a lattice level: the body, the block's lattice, the stacks stripped for the call. */
    private record Scope(Player player, int k, List<ItemStack> stripped) {
    }

    private static final ThreadLocal<Scope> SCOPE = new ThreadLocal<>();

    /** Whether a use of this block with this (non-empty) item moves the item's matter into the block. */
    public static boolean movesMatter(Block b, ItemStack stack) {
        if (b instanceof BeehiveBlock) return stack.is(Items.GLASS_BOTTLE);
        //#if MC >= 1.21.2
        return b instanceof JukeboxBlock || b instanceof LecternBlock || b instanceof ChiseledBookShelfBlock || b instanceof DecoratedPotBlock
                || b instanceof CampfireBlock || b instanceof ShelfBlock || b instanceof FlowerPotBlock || b instanceof ComposterBlock
                || b instanceof RespawnAnchorBlock || b instanceof AbstractCauldronBlock || b instanceof VaultBlock || b instanceof CakeBlock;
        //#elif MC < 1.20.5
        //$$ return b instanceof JukeboxBlock || b instanceof LecternBlock || b instanceof ChiseledBookShelfBlock || b instanceof DecoratedPotBlock
        //$$         || b instanceof CampfireBlock || b instanceof FlowerPotBlock || b instanceof ComposterBlock
        //$$         || b instanceof RespawnAnchorBlock || b instanceof AbstractCauldronBlock || b instanceof CakeBlock;
        //#else
        //$$ // (no shelves before 1.21.9)
        //$$ return b instanceof JukeboxBlock || b instanceof LecternBlock || b instanceof ChiseledBookShelfBlock || b instanceof DecoratedPotBlock
        //$$         || b instanceof CampfireBlock || b instanceof FlowerPotBlock || b instanceof ComposterBlock
        //$$         || b instanceof RespawnAnchorBlock || b instanceof AbstractCauldronBlock || b instanceof VaultBlock || b instanceof CakeBlock;
        //#endif
    }

    /** The real scale of a stack: the scope's lattice for a stack stripped for the current use. */
    public static int scaleOf(ItemStack stack) {
        Scope s = SCOPE.get();
        if (s != null) for (ItemStack x : s.stripped) if (x == stack) return s.k;
        return ItemScale.of(stack);
    }

    /** Whether this stack was stripped for the current framed use (its holding was checked before). */
    public static boolean stripped(ItemStack stack) {
        Scope s = SCOPE.get();
        if (s != null) for (ItemStack x : s.stripped) if (x == stack) return true;
        return false;
    }

    /**
     * Whether using this block of lattice {@code k} with this stack is refused (D365): the block moves matter and the
     * item isn't of its lattice. A powered shelf swaps the hotbar, so every item there must be of its lattice.
     */
    public static boolean refuses(BlockBehaviour.BlockStateBase state, ItemStack stack, int k, @Nullable Player player) {
        Block b = state.getBlock();
        //#if MC >= 1.21.2
        if (b instanceof ShelfBlock && player != null && state.getValue(ShelfBlock.POWERED)) {
            Inventory inv = player.getInventory();
            for (int i = 0; i < Inventory.getSelectionSize(); i++) {
                ItemStack h = inv.getItem(i);
                if (!h.isEmpty() && scaleOf(h) != k) return true;
            }
            return false;
        }
        //#else
        //$$
        //#endif
        if (stack.isEmpty() || stack.getItem() instanceof WandItem) return false;
        return movesMatter(b, stack) && scaleOf(stack) != k;
    }

    /**
     * A block use of {@code Hands.use} in its lattice level with the player framed (D366): the accepted held stack (and
     * a powered shelf's hotbar) is stripped for the call, what the inventory receives meanwhile is stamped with the
     * lattice, and the stripped stacks still in the inventory afterwards get their stamp back.
     */
    public static InteractionResult use(Player p, InteractionHand hand, Level level, BlockBehaviour.BlockStateBase state,
                                        Supplier<InteractionResult> action) {
        int k = Boundary.latticeOf(level);
        if (k == 0 || level.isClientSide()) return action.get();
        Scope prev = SCOPE.get();
        Scope s = new Scope(p, k, new ArrayList<>(2));
        ItemStack held = p.getItemInHand(hand);
        Block b = state.getBlock();
        if (!refuses(state, held, k, p)) {
            //#if MC >= 1.21.2
            if (b instanceof ShelfBlock && state.getValue(ShelfBlock.POWERED)) {
                Inventory inv = p.getInventory();
                for (int i = 0; i < Inventory.getSelectionSize(); i++) strip(s, p, inv.getItem(i), k);
            } else if (!held.isEmpty() && movesMatter(b, held)) {
                strip(s, p, held, k);
            }
            //#else
            //$$ if (!held.isEmpty() && movesMatter(b, held)) {
            //$$     strip(s, p, held, k);
            //$$ }
            //#endif
        }
        SCOPE.set(s);
        try {
            return action.get();
        } finally {
            SCOPE.set(prev);
            for (ItemStack x : s.stripped) if (!x.isEmpty() && ItemScale.of(x) == 0 && owns(p, x)) x.set(GBComponents.SCALE, k);
        }
    }

    private static void strip(Scope s, Player p, ItemStack stack, int k) {
        if (stack.isEmpty() || ItemScale.of(stack) != k || !ItemLaws.canHold(p, stack)) return;
        stack.remove(GBComponents.SCALE);
        s.stripped.add(stack);
    }

    private static boolean owns(Player p, ItemStack stack) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == stack) return true;
        return false;
    }

    /**
     * A stack the player's inventory receives (add, setItem, setItemInHand): stamped with the lattice of the block being
     * used, when it comes unstamped during a framed block use of that player (D366).
     */
    public static void handed(@Nullable Player receiver, ItemStack stack) {
        Scope s = SCOPE.get();
        if (s == null || receiver != s.player || stack.isEmpty() || ItemScale.of(stack) != 0) return;
        for (ItemStack x : s.stripped) if (x == stack) return; // its stamp comes back at the end of the use
        stack.set(GBComponents.SCALE, s.k);
    }

    /** The lattice of the framed block use running now (0 outside one): a lectern menu opened by it keeps it. */
    public static int lattice() {
        Scope s = SCOPE.get();
        return s == null ? 0 : s.k;
    }

    /**
     * A slice of cake (D367): vanilla's food times the dose of the effective ratio of the cake's lattice to the eater
     * (10.3, D310): a normal body eating a 1/8 cake gets 1/512 of a slice (nutrition rounded stochastically), a 1/8 body
     * a whole one. Vanilla's call where the cake and the body are both normal.
     */
    public static void cakeBite(FoodData food, int nutrition, float modifier, LevelAccessor level, Player eater) {
        int k = level instanceof Level l ? Boundary.latticeOf(l) : 0;
        double size = Bodies.size(eater);
        if (k == 0 && size == 1.0D) {
            food.eat(nutrition, modifier);
            return;
        }
        double r = HandlingLaw.effective(k, size);
        if (!(r <= 1.0D)) r = 1.0D;
        double dose = HandlingLaw.dose(r);
        if (dose == 1.0D) {
            food.eat(nutrition, modifier);
            return;
        }
        int n = HandlingLaw.stochastic(nutrition * dose, () -> eater.getRandom().nextDouble());
        float saturation = (float) (FoodConstants.saturationByModifier(nutrition, modifier) * dose);
        //#if MC >= 1.21.2
        food.eat(new FoodProperties(n, saturation, false));
        //#elif MC < 1.20.5
        //$$ gulliverblocks.version.classic.Old.feed(food, n, saturation);
        //#else
        //$$ food.eat(new FoodProperties(n, saturation, false, 1.6F, java.util.Optional.empty(), java.util.List.of()));
        //#endif
    }
}
