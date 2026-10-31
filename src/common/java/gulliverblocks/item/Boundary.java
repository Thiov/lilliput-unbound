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
 */
public final class Boundary {
    private Boundary() {}

    /** The lattice of a level: k for a lattice level, 0 for the world. */
    public static int latticeOf(@Nullable Level level) {
        return level instanceof LatticeLevel l ? l.lattice() : 0;
    }

    /** The lattice of a container: its block entity's lattice; null for containers that aren't block entities (inventories, minecarts). */
    public static @Nullable Integer latticeOf(@Nullable Container c) {
        if (c instanceof BlockEntity be) return latticeOf(be.getLevel());
        if (c instanceof CompoundContainer cc) return latticeOf(((gulliverblocks.mixin.item.CompoundContainerAccessor) cc).gb$first());
        return null;
    }

    /** May this outside stack (carrying its real scale) enter a block entity of lattice k? */
    public static boolean accepts(int k, ItemStack outside) {
        return outside.isEmpty() || ItemScale.of(outside) == k;
    }

    /** The stack as stored inside lattice k (component stripped). */
    public static ItemStack in(ItemStack outside) {
        return ItemScale.of(outside) == 0 ? outside : ItemScale.with(outside, 0);
    }

    /** The stack as it leaves lattice k (scale stamped on). */
    public static ItemStack out(int k, ItemStack inside) {
        if (inside.isEmpty() || k == ItemScale.of(inside)) return inside;
        return ItemScale.with(inside, k);
    }

    /**
     * A move into a block-entity container (hoppers, droppers, pipes, item
     * entities sucked in): allowed only when the stack's real scale is the
     * container's lattice. A stack inside a block entity is unstamped and
     * has its block entity's scale; a stack from anywhere else (an item
     * entity, a minecart, {@code from == null}) carries its scale, except
     * that an unstamped stack handed in by code inside a lattice is taken as
     * that lattice's own.
     */
    public static boolean mayMove(@Nullable Container from, Container to, ItemStack stack) {
        Integer kTo = latticeOf(to);
        if (kTo == null || stack.isEmpty()) return true;
        int s = ItemScale.of(stack);
        if (from == null) return s == 0 || kTo != 0 && s == kTo;
        Integer kFrom = latticeOf(from);
        int real = s != 0 ? s : kFrom == null ? 0 : kFrom;
        return real == kTo;
    }
}
