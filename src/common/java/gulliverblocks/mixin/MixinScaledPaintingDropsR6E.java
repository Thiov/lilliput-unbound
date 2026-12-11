package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A scaled painting drops a painting of its home lattice (D341). */
@Mixin(Painting.class)
public abstract class MixinScaledPaintingDropsR6E {
    @ModifyArg(method = "dropItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/decoration/painting/Painting;spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"),
            index = 1)
    private ItemStack gb$r6ePaintingItem(ItemStack stack) {
        return EntityItems.stamp((Entity) (Object) this, stack);
    }
}
