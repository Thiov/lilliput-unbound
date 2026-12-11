package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.EquipmentDispenseItemBehavior;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A lattice dispenser puts armor, saddles and body armor on a world body in front of it, at its own scale (D353). */
@Mixin(EquipmentDispenseItemBehavior.class)
public abstract class MixinDispenserSightR6B {
    @Inject(method = "dispenseEquipment", at = @At("HEAD"), cancellable = true)
    private static void gb$r6bEquip(BlockSource source, ItemStack dispensed, CallbackInfoReturnable<Boolean> cir) {
        if (source.level() instanceof LatticeLevel l) cir.setReturnValue(Sight.equip(l, source, dispensed));
    }
}
