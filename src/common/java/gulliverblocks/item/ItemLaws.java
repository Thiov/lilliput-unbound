package gulliverblocks.item;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
//#if MC >= 1.21.2
import net.minecraft.world.item.equipment.Equippable;
//#else
//$$
//#endif
import net.minecraft.world.level.block.state.BlockState;

/**
 * The item laws of DESIGN.md 10.2 applied to the game: every hook asks here
 * with the user and the stack, and r = 1 (a normal item in a normal hand)
 * always answers vanilla. The numbers are {@link HandlingLaw}'s; the holding
 * law (D310) and what a too-big item can't do (D311) are summed up there.
 */
public final class ItemLaws {
    private ItemLaws() {}

    /**
     * The handling ratio the laws use (D310): 1 for a normal item in a normal body and for any item between the
     * body's size and 8 times it, the plain ratio below, infinite for an item the body can't hold.
     */
    public static double ratio(LivingEntity user, ItemStack stack) {
        if (user == null || stack.isEmpty()) return 1.0D;
        // The Lattice Wand fits whoever holds it (owner, play-test 4, D284): always the holder's size.
        if (stack.getItem() instanceof WandItem) return 1.0D;
        int k = ItemScale.of(stack);
        double size = Bodies.size(user);
        if (k == 0 && size == 1.0D) return 1.0D;
        return HandlingLaw.effective(k, size);
    }

    /** The plain ratio item scale / body size, for what is worn rather than held (armor, gliders, saddles; D313). */
    public static double plainRatio(LivingEntity body, ItemStack stack) {
        int k = ItemScale.of(stack);
        double size = Bodies.size(body);
        if (k == 0 && size == 1.0D) return 1.0D;
        return HandlingLaw.ratio(k, size);
    }

    /**
     * Whether this body can hold this stack at all: up to 8 times its own size (D310). The Lattice Wand always
     * (D284); a bundle or shulker box by its own scale. Gulliver asks the same through its
     * {@code ItemScale.Holding} (D312).
     */
    public static boolean canHold(LivingEntity holder, ItemStack stack) {
        if (holder == null || stack.isEmpty() || stack.getItem() instanceof WandItem) return true;
        int k = ItemScale.of(stack);
        double size = Bodies.size(holder);
        if (k == 0 && size >= 1.0D / HandlingLaw.HOLD) return true;
        return HandlingLaw.holds(Math.scalb(1.0D, k), size);
    }

    public static boolean isScaled(LivingEntity user, ItemStack stack) {
        return ratio(user, stack) != 1.0D;
    }

    /**
     * May this user use this stack (a tool, weapon, placeable, food or shield)
     * in that hand? Held (up to 8 times the body, D310), r at least 1/16,
     * shields from r = 1/2. No two-handed rule any more (D52's rule needs
     * r &gt;= 2, and no held item has r above 1, D310).
     */
    public static boolean mayUse(LivingEntity user, ItemStack stack, InteractionHand hand) {
        double r = ratio(user, stack);
        if (r == 1.0D) return true;
        if (!HandlingLaw.canUse(r)) return false;
        //#if MC >= 1.21.2
        return !stack.has(DataComponents.BLOCKS_ATTACKS) || HandlingLaw.shieldHolds(r);
        //#else
        //$$ return !(stack.getItem() instanceof net.minecraft.world.item.ShieldItem) || HandlingLaw.shieldHolds(r);
        //#endif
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

    /** Attack cooldown length (ticks): times sqrt(r) for r below 1; a too-big item swings like the fist (D311). */
    public static float cooldown(Player player, float ticks) {
        ItemStack held = player.getMainHandItem();
        double r = ratio(player, held);
        if (r == 1.0D) return ticks;
        if (!canHold(player, held)) {
            double fist = player.getAttributeBaseValue(Attributes.ATTACK_SPEED);
            return fist > 0.0D ? (float) (20.0D / fist) : ticks;
        }
        if (!HandlingLaw.canUse(r)) return ticks;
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
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty() && !canHold(player, held)) {
            // a too-big tool mines like the bare hand (D311): vanilla's tool part (its speed plus efficiency) divided out
            float tool = held.getDestroySpeed(state);
            if (tool > 1.0F) speed /= tool + (float) player.getAttributeValue(Attributes.MINING_EFFICIENCY);
        }
        return (float) (speed * miningFactor(player, state, 0));
    }

    public static double miningFactor(Player player, BlockState state, int blockLattice) {
        ItemStack tool = player.getMainHandItem();
        double body = Bodies.size(player);
        int k = ItemScale.of(tool);
        if (k == 0 && body == 1.0D && blockLattice == 0) return 1.0D;
        boolean isTool = !tool.isEmpty() && (tool.getDestroySpeed(state) > 1.0F || tool.isCorrectToolForDrops(state))
                && HandlingLaw.canUse(HandlingLaw.effective(k, body));
        // a tool bigger than the body (up to 8 times it, D310) works at the body's size: Gulliver's tiny penalty (D301)
        double toolSize = isTool ? Math.min(Math.scalb(1.0D, k), body) : body;
        return HandlingLaw.mining(toolSize, Math.scalb(1.0D, blockLattice));
    }

    /** A raised shield blocks only attackers whose size is at most twice its scale (10.2), and never one too big to hold (D311). */
    public static boolean shieldBlocks(LivingEntity body, DamageSource source) {
        //#if MC >= 1.21.2
        ItemStack shield = body.getItemBlockingWith();
        //#else
        //$$ ItemStack shield = body.isBlocking() ? body.getUseItem() : null;
        //#endif
        if (shield != null && !canHold(body, shield)) return false;
        Entity attacker = source.getEntity();
        if (shield == null || attacker == null) return true;
        int k = ItemScale.of(shield);
        double size = Bodies.size(attacker);
        if (k == 0 && size == 1.0D) return true;
        return HandlingLaw.shieldBlocks(Math.scalb(1.0D, k), size);
    }

    /** Bow and crossbow draw time multiplier: r (1 for one that can't be used: its use never starts, D311). */
    public static double drawTime(LivingEntity user, ItemStack launcher) {
        double r = ratio(user, launcher);
        return HandlingLaw.canUse(r) ? HandlingLaw.drawTime(r) : 1.0D;
    }

    /**
     * Once per player tick: an item in use that is too big to hold stops (a shield held up, a bow drawn, food;
     * D311); armor and gliders that don't fit come off (into the inventory, else dropped; dropped at once when
     * too big to carry, D316); then what the body can't carry leaves it ({@link Carrying#tick}).
     */
    public static void tickPlayer(ServerPlayer player) {
        if (player.isUsingItem() && !canHold(player, player.getUseItem())) player.stopUsingItem();
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = player.getItemBySlot(slot);
            if (worn.isEmpty() || fits(player, worn)) continue;
            player.setItemSlot(slot, ItemStack.EMPTY);
            if (Carrying.exempt(player) || canHold(player, worn)) stow(player, worn);
            else Carrying.dropAtFeet(player, worn);
        }
        Carrying.tick(player);
    }

    /**
     * Armor and gliders fit only the body's own lattice (2^-1/2 &lt;= r &lt;= 2^1/2 for the plain ratio, D313: a
     * 1/8 player wears 1/8 armor, not 1/4 or normal armor); saddles, body armor and other wearables within one
     * lattice (plain ratio).
     */
    public static boolean fits(LivingEntity body, ItemStack worn) {
        double r = plainRatio(body, worn);
        if (r == 1.0D) return true;
        //#if MC >= 1.21.2
        if (worn.has(DataComponents.GLIDER)) return HandlingLaw.armorFits(r);
        Equippable eq = worn.get(DataComponents.EQUIPPABLE);
        if (eq == null || eq.slot() == EquipmentSlot.BODY || eq.slot() == EquipmentSlot.SADDLE) return HandlingLaw.wearableFits(r);
        //#else
        //$$ // before 1.21.2: elytras are the gliders, an item's slot is its Equipable's (saddles have none)
        //$$ if (worn.getItem() instanceof net.minecraft.world.item.ElytraItem) return HandlingLaw.armorFits(r);
        //$$ net.minecraft.world.item.Equipable eq = net.minecraft.world.item.Equipable.get(worn);
        //$$ if (eq == null || eq.getEquipmentSlot() == EquipmentSlot.BODY) return HandlingLaw.wearableFits(r);
        //#endif
        return HandlingLaw.armorFits(r);
    }

    /** May this stack be equipped in that slot of this body at all (saddles, horse and wolf armor, mob armor, dispensers)? Hands always. */
    public static boolean mayEquip(LivingEntity body, ItemStack stack, EquipmentSlot slot) {
        if (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) return true;
        return fits(body, stack);
    }

    private static void stow(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) Carrying.dropAtFeet(player, stack);
    }
}
