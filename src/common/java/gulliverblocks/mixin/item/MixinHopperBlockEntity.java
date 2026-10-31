package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.Boundary;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Boundary stamping at hoppers and droppers (DESIGN.md 11.2, D29): every
 * container-to-container move and every item entity sucked in passes
 * {@link HopperBlockEntity#addItem(Container, Container, ItemStack, Direction)}.
 * Moves across lattices are refused (items only move between containers
 * of their own scale, 12.3); a stamped stack entering its own lattice is
 * stripped, and whatever is left is stamped again.
 */
@Mixin(HopperBlockEntity.class)
public abstract class MixinHopperBlockEntity {
    @Unique
    private static boolean gb$inner;

    @Inject(method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/Container;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/Direction;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true)
    private static void gb$boundary(@Nullable Container from, Container to, ItemStack stack, @Nullable Direction direction, CallbackInfoReturnable<ItemStack> cir) {
        if (gb$inner) return;
        if (!Boundary.mayMove(from, to, stack)) {
            cir.setReturnValue(stack);
            return;
        }
        Integer k = Boundary.latticeOf(to);
        if (k == null || k == 0 || ItemScale.of(stack) != k) return;
        gb$inner = true;
        try {
            cir.setReturnValue(Boundary.out(k, HopperBlockEntity.addItem(from, to, Boundary.in(stack), direction)));
        } finally {
            gb$inner = false;
        }
    }
}
