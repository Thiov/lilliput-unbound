package gulliverblocks.item;

import gulliverblocks.api.Bodies;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * What a body can't carry (owner, play-test 6; D316, D317): an item more than 8 times its body's size
 * (the holding law, D310) is not only inert in the hand (D311) but can't be carried at all. A body can't
 * pick it up (it stays on the ground for a bigger body), a player can't take it out of a container or a
 * result slot ({@link #mayTake}, the one choke point of every menu click), and what a body can no longer
 * carry after shrinking falls at its feet ({@link #tick}). Bundles and shulker boxes count by their own
 * scale. Creative and spectator players are exempt: there a too-big item stays carried, inert as before.
 *
 * <p>The player sees why: a red mark on the slot (client, {@code ScaledItems.badge}) and an action-bar
 * line ({@link #hint}), rate-limited on contact and refused takes so walking over a giant's sword
 * doesn't flood it (D315).
 */
public final class Carrying {
    /** Ticks between two hints for touching an item one can't pick up. */
    private static final int TOUCH_GAP = 60;
    /** Ticks between two hints for a refused use or take (a held use key repeats every 4 ticks). */
    private static final int TRY_GAP = 20;

    /** Per player, server thread only. */
    private static final class State {
        long lastHint = Long.MIN_VALUE / 2;
        ItemStack selected = ItemStack.EMPTY;
        boolean selectedTooBig;
    }

    private static final Map<Player, State> STATE = new WeakHashMap<>();

    private Carrying() {}

    private static State state(Player p) {
        return STATE.computeIfAbsent(p, x -> new State());
    }

    /** Creative and spectator players keep what they hold (D317). */
    public static boolean exempt(Player p) {
        return p.isCreative() || p.isSpectator();
    }

    /** May this body carry the stack: pick it up, take it out of a menu, keep it (D316)? */
    public static boolean mayCarry(LivingEntity body, ItemStack stack) {
        if (body instanceof Player p && exempt(p)) return true;
        return ItemLaws.canHold(body, stack);
    }

    /** {@code ItemEntity.playerTouch}: false, with a rate-limited hint, when the player can't carry the item. */
    public static boolean mayPickUp(Player player, ItemEntity item) {
        if (mayCarry(player, item.getItem())) return true;
        if (player instanceof ServerPlayer sp && !item.hasPickUpDelay()) hint(sp, "message.lilliput_unbound.too_big_pickup", item.getItem(), TOUCH_GAP);
        return false;
    }

    /**
     * {@code AbstractContainerMenu.doClick}'s {@code Slot.mayPickup}: a player can't take an item it can't carry
     * out of a container, a result slot or any other menu slot (pick up, quick move, swap to the hotbar,
     * gather). Its own inventory's slots stay free, so whatever it still has can be put away.
     */
    public static boolean mayTake(Player player, Slot slot) {
        if (exempt(player)) return true;
        if (slot.container instanceof Inventory inv && inv.player == player) return true;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || ItemLaws.canHold(player, stack)) return true;
        if (player instanceof ServerPlayer sp) hint(sp, "message.lilliput_unbound.too_big_pickup", stack, TRY_GAP);
        return false;
    }

    /** A use refused because the stack is too big to hold: the action-bar line (rate-limited). */
    public static void refusedUse(Player player, ItemStack stack) {
        if (player instanceof ServerPlayer sp && !stack.isEmpty() && !ItemLaws.canHold(sp, stack))
            hint(sp, "message.lilliput_unbound.too_big", stack, TRY_GAP);
    }

    /** Armor or a glider put on by use that doesn't fit the body's size (D313). */
    public static void doesntFit(Player player, ItemStack stack) {
        if (player instanceof ServerPlayer sp) hint(sp, "message.lilliput_unbound.doesnt_fit", stack, TRY_GAP);
    }

    /**
     * Once per player tick, after armor that doesn't fit came off: every stack the body can no longer carry
     * (hands, hotbar, inventory, offhand, armor slots) falls at its feet (D316), and selecting a too-big item
     * (only a creative player still has one) says so on the action bar.
     */
    public static void tick(ServerPlayer player) {
        State st = state(player);
        if (!exempt(player) && HandlingLaw.HOLD * Bodies.size(player) < 32.0D) {
            Inventory inv = player.getInventory();
            ItemStack first = ItemStack.EMPTY;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty() || ItemLaws.canHold(player, s)) continue;
                inv.setItem(i, ItemStack.EMPTY);
                if (first.isEmpty()) first = s.copy();
                dropAtFeet(player, s);
            }
            if (!first.isEmpty()) hint(player, "message.lilliput_unbound.too_big_dropped", first, 0);
        }
        ItemStack held = player.getMainHandItem();
        boolean tooBig = !held.isEmpty() && !ItemLaws.canHold(player, held);
        if (tooBig && (held != st.selected || !st.selectedTooBig)) hint(player, "message.lilliput_unbound.too_big", held, 0);
        st.selected = held;
        st.selectedTooBig = tooBig;
    }

    /** Drops a stack at the body's feet (not thrown ahead from the eyes, as a dropped hand item is). */
    public static void dropAtFeet(LivingEntity body, ItemStack stack) {
        if (stack.isEmpty() || body.level().isClientSide()) return;
        gulliverblocks.matter.DropVelocity.begin(body); // let go of, at the body's speed (D436)
        try {
            ItemEntity e = new ItemEntity(body.level(), body.getX(), body.getY() + 0.05D * Math.min(1.0D, body.getBbHeight()), body.getZ(), stack);
            e.setDefaultPickUpDelay();
            body.level().addFreshEntity(e);
        } finally {
            gulliverblocks.matter.DropVelocity.end();
        }
    }

    /** The action-bar line {@code key} with the stack's name, unless a hint went out less than {@code gap} ticks ago. */
    private static void hint(ServerPlayer player, String key, ItemStack stack, int gap) {
        if (player.connection == null) return; // self-test players have no connection
        State st = state(player);
        long now = player.level().getGameTime();
        if (gap > 0 && now - st.lastHint < gap) return;
        st.lastHint = now;
        player.sendOverlayMessage(Component.translatable(key, stack.getHoverName()).withStyle(ChatFormatting.RED));
    }
}
