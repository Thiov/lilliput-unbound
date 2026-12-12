package gulliverblocks.mixin.item;

import gulliverblocks.item.Carrying;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A mob can't pick up an item more than 8 times its size either (D316): vanilla's one pickup loop, whatever
 * each mob's own {@code wantsToPickUp} answers.
 */
@Mixin(Mob.class)
public abstract class MixinMobCarryR6 {
    //#if MC >= 1.21.2
    @Redirect(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;wantsToPickUp(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean gb$r6iMobPickUp(Mob mob, ServerLevel level, ItemStack stack) {
        return Carrying.mayCarry(mob, stack) && mob.wantsToPickUp(level, stack);
    }
    //#else
    //$$ @Redirect(method = "aiStep", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/Mob;wantsToPickUp(Lnet/minecraft/world/item/ItemStack;)Z"))
    //$$ private boolean gb$r6iMobPickUp(Mob mob, ItemStack stack) {
    //$$     return Carrying.mayCarry(mob, stack) && mob.wantsToPickUp(stack);
    //$$ }
    //#endif
}
