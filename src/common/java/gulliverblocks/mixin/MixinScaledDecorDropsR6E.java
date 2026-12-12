package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A scaled item frame (or glow frame) drops its frame at its home lattice (D341); the item it held keeps its own
 * scale (a stack in an entity carries its scale, 10.1).
 */
@Mixin(ItemFrame.class)
public abstract class MixinScaledDecorDropsR6E {
    //#if MC >= 1.21.2
    @ModifyArg(method = "dropItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/decoration/ItemFrame;spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;",
            ordinal = 0), index = 1)
    //#else
    //$$ @ModifyArg(method = "dropItem(Lnet/minecraft/world/entity/Entity;Z)V", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/decoration/ItemFrame;spawnAtLocation(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;",
    //$$         ordinal = 0), index = 0)
    //#endif
    private ItemStack gb$r6eFrameItem(ItemStack stack) {
        return EntityItems.stamp((Entity) (Object) this, stack);
    }
}
