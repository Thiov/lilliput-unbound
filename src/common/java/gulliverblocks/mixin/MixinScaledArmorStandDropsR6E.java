package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A scaled armor stand broken by a player drops an armor stand of its home lattice (D341); what it wore keeps its own scale. */
@Mixin(ArmorStand.class)
public abstract class MixinScaledArmorStandDropsR6E {
    @ModifyArg(method = "brokenByPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"),
            index = 2)
    private ItemStack gb$r6eStandItem(ItemStack stack) {
        return EntityItems.stamp((Entity) (Object) this, stack);
    }
}
