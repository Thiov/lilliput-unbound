//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A scaled vehicle (boat, chest boat, raft, every minecart) breaks into its own item at its home lattice (D341): a
 * 1/8 boat drops one 1/8 boat item, not a normal one (which was 512 times its matter).
 */
@Mixin(VehicleEntity.class)
public abstract class MixinScaledDropsR6E {
    //#if MC >= 1.21.2
    @ModifyArg(method = "destroy(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/Item;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/VehicleEntity;spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"),
            index = 1)
    //#else
    //$$ @ModifyArg(method = "destroy(Lnet/minecraft/world/item/Item;)V", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/vehicle/VehicleEntity;spawnAtLocation(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"),
    //$$         index = 0)
    //#endif
    private ItemStack gb$r6eVehicleItem(ItemStack stack) {
        return EntityItems.stamp((Entity) (Object) this, stack);
    }
}
//#endif
