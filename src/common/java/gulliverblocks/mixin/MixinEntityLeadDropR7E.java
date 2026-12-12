package gulliverblocks.mixin;

import gulliverblocks.matter.Leads;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The lead a broken leash drops is of its lead's scale (round 7, D377): every drop passes this overload. */
@Mixin(Entity.class)
public abstract class MixinEntityLeadDropR7E {
    //#if MC >= 1.21.2
    @ModifyVariable(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), argsOnly = true)
    //#else
    //$$ @ModifyVariable(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;",
    //$$         at = @At("HEAD"), argsOnly = true)
    //#endif
    private ItemStack gb$r7eLeadAtScale(ItemStack stack) {
        return Leads.drop((Entity) (Object) this, stack);
    }
}
