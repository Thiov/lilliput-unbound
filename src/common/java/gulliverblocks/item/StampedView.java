package gulliverblocks.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Boundary stamping at menus (DESIGN.md 11.2, D29, D55): the container that
 * a menu's slots of a lattice block entity see. It shows every stack of the
 * block entity stamped with the lattice's scale and writes stacks back
 * stripped, so the block entity keeps unstamped items and the player only
 * ever holds stamped ones. Menus mutate slot stacks in place (grow, shrink)
 * and then call {@code setChanged}, so each slot's shown stack is kept and
 * compared with a snapshot: a changed shown stack is written back, a changed
 * stored stack is shown anew. One view per block-entity container, shared
 * by every menu open on it.
 */
public final class StampedView implements Container {
    private static final Map<Container, StampedView> VIEWS = new WeakHashMap<>();

    private final Container inner;
    private final int k;
    private ItemStack[] shown = new ItemStack[0];
    private ItemStack[] shownSnap = new ItemStack[0];
    private ItemStack[] storedSnap = new ItemStack[0];

    private StampedView(Container inner, int k) {
        this.inner = inner;
        this.k = k;
    }

    /** The view of a lattice block entity's container (k != 0); the container itself otherwise. */
    public static Container of(Container c) {
        if (c instanceof StampedView) return c;
        Integer k = Boundary.latticeOf(c);
        if (k == null || k == 0) return c;
        synchronized (VIEWS) {
            return VIEWS.computeIfAbsent(c, x -> new StampedView(x, k));
        }
    }

    public int lattice() {
        return k;
    }

    public Container inner() {
        return inner;
    }

    private void grow() {
        int n = inner.getContainerSize();
        if (shown.length == n) return;
        ItemStack[] a = new ItemStack[n], b = new ItemStack[n], c = new ItemStack[n];
        for (int i = 0; i < n; i++) {
            a[i] = i < shown.length ? shown[i] : null;
            b[i] = i < shownSnap.length ? shownSnap[i] : null;
            c[i] = i < storedSnap.length ? storedSnap[i] : null;
        }
        shown = a;
        shownSnap = b;
        storedSnap = c;
    }

    /** Writes a shown stack the menu changed back to the block entity, then shows the stored stack if it changed. */
    private void sync(int i) {
        grow();
        if (i < 0 || i >= shown.length) return;
        if (shown[i] != null && !ItemStack.matches(shown[i], shownSnap[i])) {
            ItemStack stored = Boundary.in(k, shown[i]);
            inner.setItem(i, stored.isEmpty() ? ItemStack.EMPTY : stored);
            remember(i, shown[i]);
            return;
        }
        ItemStack stored = inner.getItem(i);
        if (shown[i] == null || !ItemStack.matches(stored, storedSnap[i])) {
            remember(i, Boundary.out(k, stored.copy()));
        }
    }

    private void remember(int i, ItemStack view) {
        shown[i] = view;
        shownSnap[i] = view.copy();
        storedSnap[i] = inner.getItem(i).copy();
    }

    @Override
    public int getContainerSize() {
        return inner.getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        flush();
        return inner.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        sync(slot);
        return slot >= 0 && slot < shown.length ? shown[slot] : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        sync(slot);
        ItemStack out = Boundary.out(k, inner.removeItem(slot, count));
        if (slot >= 0 && slot < shown.length) remember(slot, Boundary.out(k, inner.getItem(slot).copy()));
        return out;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        sync(slot);
        ItemStack out = Boundary.out(k, inner.removeItemNoUpdate(slot));
        if (slot >= 0 && slot < shown.length) remember(slot, ItemStack.EMPTY);
        return out;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        grow();
        inner.setItem(slot, Boundary.in(k, stack));
        if (slot >= 0 && slot < shown.length) remember(slot, stack);
    }

    @Override
    public int getMaxStackSize() {
        return inner.getMaxStackSize();
    }

    //#if MC >= 1.20.5
    @Override
    public int getMaxStackSize(ItemStack stack) {
        return inner.getMaxStackSize(Boundary.in(k, stack));
    }
    //#endif

    /** Writes back every shown stack the menu changed. */
    public void flush() {
        grow();
        for (int i = 0; i < shown.length; i++) {
            if (shown[i] != null && !ItemStack.matches(shown[i], shownSnap[i])) sync(i);
        }
    }

    @Override
    public void setChanged() {
        flush();
        inner.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return inner.stillValid(player);
    }

    @Override
    public void startOpen(ContainerUser user) {
        inner.startOpen(user);
    }

    @Override
    public void stopOpen(ContainerUser user) {
        flush();
        inner.stopOpen(user);
    }

    //#if MC >= 1.21.2
    @Override
    public java.util.List<ContainerUser> getEntitiesWithContainerOpen() {
        return inner.getEntitiesWithContainerOpen();
    }

    //#else
    //$$
    //#endif
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return Boundary.menuTakes(this, k, stack) && inner.canPlaceItem(slot, Boundary.in(k, stack));
    }

    @Override
    public void clearContent() {
        inner.clearContent();
        grow();
        for (int i = 0; i < shown.length; i++) shown[i] = null;
    }
}
