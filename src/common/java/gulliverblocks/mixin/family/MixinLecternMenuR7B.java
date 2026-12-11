package gulliverblocks.mixin.family;

import gulliverblocks.family.Insertion;
import gulliverblocks.item.Boundary;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The lectern's "take book" button runs after the use that opened the menu: the menu keeps the lattice it was opened
 * in and the book it hands out is stamped with it (D366).
 */
@Mixin(LecternMenu.class)
public abstract class MixinLecternMenuR7B {
    @Unique
    private int gb$r7bLattice;

    @Inject(method = "<init>(ILnet/minecraft/world/Container;Lnet/minecraft/world/inventory/ContainerData;)V", at = @At("RETURN"))
    private void gb$r7bOpened(int id, Container lectern, ContainerData data, CallbackInfo ci) {
        gb$r7bLattice = Insertion.lattice();
    }

    @Redirect(method = "clickMenuButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Container;removeItemNoUpdate(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r7bTakeBook(Container lectern, int slot) {
        return Boundary.out(gb$r7bLattice, lectern.removeItemNoUpdate(slot));
    }
}
