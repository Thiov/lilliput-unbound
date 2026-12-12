package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.dispenser.BlockSource;
//#if MC >= 1.21.2
import net.minecraft.core.dispenser.EquipmentDispenseItemBehavior;
//#else
//$$
//#endif
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A lattice dispenser puts armor, saddles and body armor on a world body in front of it, at its own scale (D353). */
//#if MC >= 1.21.2
@Mixin(EquipmentDispenseItemBehavior.class)
//#else
//$$ @Mixin(net.minecraft.world.item.ArmorItem.class)
//#endif
public abstract class MixinDispenserSightR6B {
    //#if MC >= 1.21.2
    @Inject(method = "dispenseEquipment", at = @At("HEAD"), cancellable = true)
    //#else
    //$$ @Inject(method = "dispenseArmor", at = @At("HEAD"), cancellable = true)
    //#endif
    private static void gb$r6bEquip(BlockSource source, ItemStack dispensed, CallbackInfoReturnable<Boolean> cir) {
        if (source.level() instanceof LatticeLevel l) cir.setReturnValue(Sight.equip(l, source, dispensed));
    }
}
