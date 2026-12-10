package gulliverblocks.item;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The item laws of DESIGN.md 10.2 applied to the game: every hook asks here
 * with the user and the stack, and r = 1 (a normal item in a normal hand)
 * always answers vanilla. The numbers are {@link HandlingLaw}'s.
 */
public final class ItemLaws {
    /** The movement penalty of a two-handed item (2 < r <= 4). */
    public static final Identifier HEAVY = GulliverBlocks.id("heavy_item");

    private ItemLaws() {}

    /** r = item scale / user size; exactly 1 for a normal item in a normal body. */
    public static double ratio(LivingEntity user, ItemStack stack) {
        if (user == null || stack.isEmpty()) return 1.0D;
        // The Lattice Wand fits whoever holds it (owner, play-test 4, D284): always the holder's size.
        if (stack.getItem() instanceof WandItem) return 1.0D;
        int k = ItemScale.of(stack);
        double size = Bodies.size(user);
        if (k == 0 && size == 1.0D) return 1.0D;
        return HandlingLaw.effective(k, size);
    }

    public static boolean isScaled(LivingEntity user, ItemStack stack) {
        return ratio(user, stack) != 1.0D;
    }

    /**
     * May this user use this stack (a tool, weapon, placeable, food or shield)
     * in that hand? Use window 1/16 <= r <= 4, two-handed items need an empty
     * other hand, shields 1/2 <= r <= 2.
     */
    public static boolean mayUse(LivingEntity user, ItemStack stack, InteractionHand hand) {
        double r = ratio(user, stack);
        if (r == 1.0D) return true;
        if (!HandlingLaw.canUse(r)) return false;
        if (stack.has(DataComponents.BLOCKS_ATTACKS) && !HandlingLaw.shieldHolds(r)) return false;
        if (HandlingLaw.bothHands(r) && hand != null) {
            InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            if (!user.getItemInHand(other).isEmpty()) return false;
        }
        return true;
    }

    /** Melee damage: the weapon part (attribute above the body's base) times r. */
    public static float meleeDamage(Player player, float damage) {
        ItemStack weapon = player.getMainHandItem();
        double r = ratio(player, weapon);
        if (r == 1.0D) return damage;
        float base = (float) player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        if (damage <= base) return damage;
        double weaponPart = mayUse(player, weapon, InteractionHand.MAIN_HAND) ? HandlingLaw.damage(r) : 0.0D;
        return (float) (base + (damage - base) * weaponPart);
    }

    /** Knockback (weapon part) times r. */
    public static float knockback(LivingEntity user, float knockback) {
        double r = ratio(user, user.getMainHandItem());
        if (r == 1.0D) return knockback;
        return (float) (knockback * HandlingLaw.knockback(r));
    }

    /** Attack cooldown length (ticks) times r for r >= 1, sqrt(r) below. */
    public static float cooldown(Player player, float ticks) {
        double r = ratio(player, player.getMainHandItem());
        if (r == 1.0D || !HandlingLaw.canUse(r)) return ticks;
        return (float) (ticks * HandlingLaw.cooldown(r));
    }

    private static final ThreadLocal<LivingEntity> WEAR_USER = new ThreadLocal<>();

    /** The mob whose equipment is being worn (Fabric: vanilla passes no user below the slot overload). */
    public static LivingEntity wearUser() {
        return WEAR_USER.get();
    }

    public static void setWearUser(LivingEntity user) {
        if (user == null) WEAR_USER.remove();
        else WEAR_USER.set(user);
    }

    /** Durability points of one use: vanilla times r^-2, rounded stochastically. */
    public static int wear(LivingEntity user, ItemStack stack, int amount) {
        if (user == null || amount <= 0) return amount;
        double r = ratio(user, stack);
        if (r == 1.0D) return amount;
        return HandlingLaw.wearPoints(amount, r, () -> user.getRandom().nextDouble());
    }

    /**
     * Mining speed ratio law (9.2): s_tool / s_block, s_tool = the held item's
     * scale when it is a tool for the block, else the body's size. Blocks
     * mined in the world are lattice 0; P3's frame-shifted mining passes the
     * block's lattice through {@link #miningFactor(Player, BlockState, int)}.
     */
    public static float destroySpeed(Player player, BlockState state, float speed) {
        return (float) (speed * miningFactor(player, state, 0));
    }

    public static double miningFactor(Player player, BlockState state, int blockLattice) {
        ItemStack tool = player.getMainHandItem();
        double body = Bodies.size(player);
        int k = ItemScale.of(tool);
        if (k == 0 && body == 1.0D && blockLattice == 0) return 1.0D;
        boolean isTool = !tool.isEmpty() && (tool.getDestroySpeed(state) > 1.0F || tool.isCorrectToolForDrops(state))
                && HandlingLaw.canUse(HandlingLaw.effective(k, body));
        // a tool bigger than the body works at the body's size: Gulliver's tiny penalty (D301)
        double toolSize = isTool ? Math.min(Math.scalb(1.0D, k), body) : body;
        return HandlingLaw.mining(toolSize, Math.scalb(1.0D, blockLattice));
    }

    /** A raised shield blocks only attackers whose size is at most twice its scale (10.2). */
    public static boolean shieldBlocks(LivingEntity body, DamageSource source) {
        ItemStack shield = body.getItemBlockingWith();
        Entity attacker = source.getEntity();
        if (shield == null || attacker == null) return true;
        int k = ItemScale.of(shield);
        double size = Bodies.size(attacker);
        if (k == 0 && size == 1.0D) return true;
        return HandlingLaw.shieldBlocks(Math.scalb(1.0D, k), size);
    }

    /** Bow and crossbow draw time multiplier. */
    public static double drawTime(LivingEntity user, ItemStack launcher) {
        return HandlingLaw.drawTime(ratio(user, launcher));
    }

    /** Eating and drinking time multiplier (10.3): clamp(r, 1, 4). */
    public static int useDuration(LivingEntity user, ItemStack stack, int ticks) {
        if (user == null || ticks <= 0 || !stack.has(DataComponents.CONSUMABLE)) return ticks;
        double r = ratio(user, stack);
        if (r == 1.0D) return ticks;
        return (int) Math.round(ticks * HandlingLaw.eatTime(r));
    }

    /**
     * Once per player tick: armor and wearables that don't fit come off (into
     * the inventory, else dropped), and two-handed items slow the body down.
     * An item that can't be held (r > 4) stays in its slot but does nothing
     * ({@link #mayUse} refuses it, its damage part is 0, it mines like a hand).
     */
    public static void tickPlayer(ServerPlayer player) {
        double slow = 1.0D;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.isEmpty()) continue;
            double r = ratio(player, stack);
            if (r != 1.0D) slow = Math.min(slow, HandlingLaw.movement(r));
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = player.getItemBySlot(slot);
            if (worn.isEmpty() || fits(player, worn)) continue;
            player.setItemSlot(slot, ItemStack.EMPTY);
            stow(player, worn);
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean has = speed.getModifier(HEAVY) != null;
        if (slow < 1.0D && !has) {
            speed.addTransientModifier(new AttributeModifier(HEAVY, slow - 1.0D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (slow >= 1.0D && has) {
            speed.removeModifier(HEAVY);
        }
    }

    /** Armor fits in the body's own lattice (2^-1/2 <= r <= 2^1/2); elytra, saddles, body armor and other wearables within one lattice. */
    public static boolean fits(LivingEntity body, ItemStack worn) {
        double r = ratio(body, worn);
        if (r == 1.0D) return true;
        if (worn.has(DataComponents.GLIDER)) return HandlingLaw.wearableFits(r);
        Equippable eq = worn.get(DataComponents.EQUIPPABLE);
        if (eq == null || eq.slot() == EquipmentSlot.BODY || eq.slot() == EquipmentSlot.SADDLE) return HandlingLaw.wearableFits(r);
        return HandlingLaw.armorFits(r);
    }

    /** May this stack be equipped in that slot of this body at all (saddles, horse and wolf armor, mob armor, dispensers)? Hands always. */
    public static boolean mayEquip(LivingEntity body, ItemStack stack, EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) return true;
        return fits(body, stack);
    }

    private static void stow(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) player.spawnAtLocation(player.level(), stack);
    }
}
