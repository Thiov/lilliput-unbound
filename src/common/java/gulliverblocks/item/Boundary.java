package gulliverblocks.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Boundary stamping (DESIGN.md 11.2, D29): a block entity in lattice k keeps
 * its items without the scale component; the lattice defines their scale.
 * In: only items of scale k are accepted, and the component is stripped.
 * Out: the lattice's scale is stamped on. Block entities in the world are
 * lattice 0 and accept only scale-0 items. Inside one lattice nothing
 * changes, so every machine runs unmodified.
 *
 * Storage (chests, barrels, shulker boxes) also takes smaller items through its
 * menus (D408, owner: "storage only"): such a stack keeps its own scale stamped
 * inside (a normal one in a bigger lattice an explicit 0), so a stamp present on
 * a stack always names its real scale, inside or out, and an unstamped stack is
 * its block entity's own. Hoppers, pipes and machines stay exact.
 */
public final class Boundary {
    private Boundary() {}

    /** The lattice of a level: k for a lattice level, 0 for the world. */
    public static int latticeOf(@Nullable Level level) {
        return level instanceof LatticeLevel l ? l.lattice() : 0;
    }

    /**
     * The lattice of a container: its block entity's lattice, a container vehicle's home lattice (chest boats, chest and
     * hopper minecarts: 12.3, D341); null for other containers (inventories, animals' chests).
     */
    public static @Nullable Integer latticeOf(@Nullable Container c) {
        if (c instanceof BlockEntity be) return latticeOf(be.getLevel());
        if (c instanceof CompoundContainer cc) return latticeOf(((gulliverblocks.mixin.item.CompoundContainerAccessor) cc).gb$first());
        if (c instanceof net.minecraft.world.entity.vehicle.ContainerEntity && c instanceof net.minecraft.world.entity.Entity e)
            return gulliverblocks.matter.EntityItems.home(e);
        return null;
    }

    /** May this outside stack (carrying its real scale) enter a block entity of lattice k? */
    public static boolean accepts(int k, ItemStack outside) {
        return outside.isEmpty() || ItemScale.of(outside) == k;
    }

    /** Storage that takes items of its own scale or smaller through its menus (D408): chests, barrels, shulker boxes. */
    public static boolean isStorage(@Nullable Container c) {
        if (c instanceof StampedView v) c = v.inner();
        if (c instanceof CompoundContainer cc) c = ((gulliverblocks.mixin.item.CompoundContainerAccessor) cc).gb$first();
        return c instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
                || c instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity
                || c instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
    }

    /** May a menu put a stack of scale s into a container of lattice k: its own scale, or smaller for storage (D408). */
    public static boolean menuTakes(Container c, int k, ItemStack outside) {
        int s = ItemScale.of(outside);
        return s == k || (s < k && isStorage(c));
    }

    /** The real scale of a stack inside a container of lattice {@code k}: its stamp if it has one, else k (D408). */
    public static int realScale(int k, ItemStack inside) {
        if (inside.isEmpty() || gulliverblocks.init.GBComponents.SCALE == null) return k;
        Integer s = inside.get(gulliverblocks.init.GBComponents.SCALE);
        return s == null ? k : s;
    }

    /** The stack as stored inside lattice k (component stripped). */
    public static ItemStack in(ItemStack outside) {
        return ItemScale.of(outside) == 0 ? outside : ItemScale.with(outside, 0);
    }

    /**
     * The stack as stored inside lattice k: its own scale unstamped; a smaller one (storage, D408) keeps its stamp,
     * a normal one in a bigger lattice an explicit 0.
     */
    public static ItemStack in(int k, ItemStack outside) {
        if (outside.isEmpty()) return outside;
        int s = ItemScale.of(outside);
        if (s == k) return in(outside);
        if (s != 0) return outside;
        ItemStack out = outside.copy();
        out.set(gulliverblocks.init.GBComponents.SCALE, 0);
        return out;
    }

    /** The stack as it leaves lattice k: a stamp present names its real scale (D408), an unstamped one is k's. */
    public static ItemStack out(int k, ItemStack inside) {
        if (inside.isEmpty()) return inside;
        int s = realScale(k, inside);
        if (s == ItemScale.of(inside) && (s != 0 || !inside.has(gulliverblocks.init.GBComponents.SCALE))) return inside;
        return ItemScale.with(inside, s);
    }

    /**
     * A move into a block-entity container (hoppers, droppers, pipes, item
     * entities sucked in): allowed only when the stack's real scale is the
     * container's lattice. A stack inside a block entity is unstamped and
     * has its block entity's scale; a stack from anywhere else (an item
     * entity, a minecart, {@code from == null}) carries its scale, except
     * that an unstamped stack handed in by code inside a lattice is taken as
     * that lattice's own. A container vehicle (a hopper minecart sucking in
     * item entities) lives in the world, where an unstamped stack is a
     * normal one (D369).
     */
    public static boolean mayMove(@Nullable Container from, Container to, ItemStack stack) {
        Integer kTo = latticeOf(to);
        if (kTo == null || stack.isEmpty()) return true;
        int s = ItemScale.of(stack);
        if (from == null && to instanceof net.minecraft.world.entity.Entity) return s == kTo;
        if (from == null) return s == 0 || kTo != 0 && s == kTo;
        Integer kFrom = latticeOf(from);
        int real = realScale(kFrom == null ? 0 : kFrom, stack); // a smaller stack in storage keeps its stamp (D408)
        return real == kTo;
    }

    /**
     * May a menu slot on this container take the stack? For slot classes
     * that override {@code Slot.mayPlace} without calling it (round 4, D212):
     * a lattice block entity's view takes only its lattice's scale, a block
     * entity in the world only scale 0; other containers decide themselves.
     */
    public static boolean slotTakes(Container container, ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (container instanceof StampedView v) return menuTakes(v, v.lattice(), stack);
        Integer k = latticeOf(container);
        return k == null || menuTakes(container, k, stack);
    }
}
