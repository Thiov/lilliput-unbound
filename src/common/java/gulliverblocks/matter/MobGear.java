package gulliverblocks.matter;

import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBComponents;
import gulliverblocks.item.ItemLaws;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;

import java.util.HashSet;
import java.util.Set;

/**
 * What a mob holds, at its scale (round 7, D375, D376; self-test part 27).
 *
 * <p>D375: a mob made in a lattice level is exported with its equipment and carried inventory stamped with that
 * lattice: items inside a lattice carry no scale (D29), so the bow a 1/8 skeleton got from its spawn (or from an
 * equipment loot table) is a 1/8 bow once the skeleton is in the world. Its ammo follows the bow (D345), its drops
 * are what it holds. Stacks that already carry a scale keep it.
 *
 * <p>D376: the holding law (D310) for mobs: an item more than 8 times the mob is inert in its hands, as for players
 * (D311). It is not its weapon (no enchantments, damage bonus, wear or on-hit effects), its attack damage is the
 * attribute without that item's modifiers, AI that asks what the mob holds doesn't see it (no bow, crossbow or
 * trident goal; a skeleton falls back to melee), and a ranged shot from a too-big launcher or trident never leaves.
 */
public final class MobGear {
    private MobGear() {}

    // ------------------------------------------------------------------ D375: equipment leaves a lattice at its scale

    /** An exported living body's equipment and carried inventory become matter of lattice k (unstamped stacks only). */
    public static void stamp(LivingEntity body, int k) {
        if (k == 0 || body instanceof Player || GBComponents.SCALE == null) return;
        for (EquipmentSlot slot : EquipmentSlot.VALUES) stampStack(body.getItemBySlot(slot), k);
        if (body instanceof InventoryCarrier carrier) {
            Container inv = carrier.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) stampStack(inv.getItem(i), k);
        }
    }

    private static void stampStack(ItemStack stack, int k) {
        // in place: the stack is the copy's own (restoreFrom loaded it); no equip event, no sound
        if (!stack.isEmpty() && ItemScale.of(stack) == 0) stack.set(GBComponents.SCALE, k);
    }

    // ------------------------------------------------------------------ D376: the holding law for mobs

    /** A non-player mob, on the server: the bodies D376 applies to (players have D311's own hooks). */
    public static boolean applies(LivingEntity body) {
        return body instanceof Mob && !body.level().isClientSide();
    }

    /** Whether a mob can use this held stack at all (the holding law; true for everything else). */
    public static boolean usable(LivingEntity body, ItemStack stack) {
        return stack.isEmpty() || !applies(body) || ItemLaws.canHold(body, stack);
    }

    /** A mob's melee damage from its attribute, less the modifiers of a main-hand item too big for it. */
    public static float meleeDamage(Mob mob, float damage) {
        ItemStack weapon = mob.getMainHandItem();
        if (usable(mob, weapon)) return damage;
        AttributeInstance inst = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (inst == null) return damage;
        Set<Identifier> ids = new HashSet<>();
        weapon.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.value() == Attributes.ATTACK_DAMAGE.value()) ids.add(modifier.id());
        });
        if (ids.isEmpty()) return damage;
        // the attribute as it would be without the item: a detached copy, nothing on the mob changes
        AttributeInstance without = new AttributeInstance(Attributes.ATTACK_DAMAGE, i -> {});
        without.setBaseValue(inst.getBaseValue());
        for (AttributeModifier m : inst.getModifiers()) if (!ids.contains(m.id())) without.addTransientModifier(m);
        return (float) without.getValue();
    }

    /**
     * A ranged shot of a mob whose launcher or trident is too big for it never leaves (the AI doesn't pick the
     * ranged goal, this catches direct calls and goals that look at the item themselves).
     */
    public static boolean shotRefused(Projectile projectile, ItemStack item) {
        if (!(projectile.getOwner() instanceof Mob mob) || mob.level().isClientSide()) return false;
        ItemStack weapon = projectile.getWeaponItem();
        if ((weapon == null || weapon.isEmpty()) && item.getItem() instanceof TridentItem) weapon = item;
        return weapon != null && !weapon.isEmpty() && !ItemLaws.canHold(mob, weapon);
    }
}
