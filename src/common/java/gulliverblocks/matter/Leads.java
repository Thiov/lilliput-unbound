package gulliverblocks.matter;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.entity.Entity;
//#if MC >= 1.20.5
import net.minecraft.world.entity.Leashable;
//#endif
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A leash is the lead it was made of (round 7, D377): a leash holds no item, so the leashed mob remembers the lead's
 * lattice in a saved tag ({@link #TAG}) and the lead it drops when the leash breaks is of that lattice. Leashed by a
 * player: the lead in the player's hand (main hand first). A leash that knows no lead (made by a command, or older than
 * this rule) is at the lattice of a scaled holder it hangs on when it breaks (a 1/8 knot drops a 1/8 lead).
 */
public final class Leads {
    private Leads() {}

    /** Saved entity tag prefix: the lattice of the lead a mob is leashed with. */
    public static final String TAG = "lilliput_unbound.lead.";

    //#if MC >= 1.20.5
    /** Mob.setLeashData: a new leash takes the scale of the lead in its player's hand; a dropped one keeps its holder's. */
    public static void onLeashData(Mob mob, Leashable.@Nullable LeashData next) {
        onLeashData(mob, mob, next);
    }

    /** The same for any leashable entity: boats are leashed too (round 8, D393). */
    public static void onLeashData(Entity mob, Leashable leashable, Leashable.@Nullable LeashData next) {
        if (mob.level().isClientSide()) return;
        if (next != null) {
            if (next.leashHolder instanceof Player player) {
                ItemStack lead = player.getMainHandItem().is(Items.LEAD) ? player.getMainHandItem() : player.getOffhandItem();
                if (lead.is(Items.LEAD)) set(mob, ItemScale.of(lead));
            }
            return;
        }
        Leashable.LeashData old = leashable.getLeashData();
        if (old != null && old.leashHolder != null && lattice(mob) == null) {
            int k = EntityItems.home(old.leashHolder);
            if (k != 0) set(mob, k);
        }
    }
    //#else
    //$$ /** Mob.setLeashedTo and dropLeash (null): a new leash takes the scale of the lead in its player's hand; a dropped one keeps its holder's. */
    //$$ public static void onLeash(Mob mob, @Nullable Entity holder) {
    //$$     if (mob.level().isClientSide()) return;
    //$$     if (holder != null) {
    //$$         if (holder instanceof Player player) {
    //$$             ItemStack lead = player.getMainHandItem().is(Items.LEAD) ? player.getMainHandItem() : player.getOffhandItem();
    //$$             if (lead.is(Items.LEAD)) set(mob, ItemScale.of(lead));
    //$$         }
    //$$         return;
    //$$     }
    //$$     Entity old = mob.getLeashHolder();
    //$$     if (old != null && lattice(mob) == null) {
    //$$         int k = EntityItems.home(old);
    //$$         if (k != 0) set(mob, k);
    //$$     }
    //$$ }
    //#endif

    /** Entity.spawnAtLocation: a plain lead dropped by a leashed mob is of its leash's lattice (the tag is used up). */
    public static ItemStack drop(Entity e, ItemStack stack) {
        if (!stack.is(Items.LEAD) || ItemScale.of(stack) != 0 || e.level().isClientSide()) return stack;
        Integer k = lattice(e);
        if (k == null) return stack;
        set(e, null);
        return k == 0 ? stack : ItemScale.with(stack, k);
    }

    /** The lattice of the lead this entity is (or was last) leashed with, null when it knows none. */
    public static @Nullable Integer lattice(Entity e) {
        if (e.entityTags().isEmpty()) return null;
        for (String t : e.entityTags()) {
            if (!t.startsWith(TAG)) continue;
            try {
                return Integer.parseInt(t.substring(TAG.length()));
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private static void set(Entity e, @Nullable Integer k) {
        for (String t : List.copyOf(e.entityTags())) if (t.startsWith(TAG)) e.removeTag(t);
        if (k != null) e.addTag(TAG + k);
    }
}
