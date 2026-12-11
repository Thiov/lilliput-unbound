package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A scaled armor stand broken by a player drops an armor stand of its home lattice (D341); what it wore keeps its own
 * scale. Both drop at the stand's own position, vanilla's offsets from its block in its units (round 7, D378): a 1/8
 * stand's equipment no longer pops out of the world block above it.
 */
@Mixin(ArmorStand.class)
public abstract class MixinScaledArmorStandDropsR6E {
    @Redirect(method = "brokenByPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private void gb$r6eStandItem(Level level, BlockPos pos, ItemStack stack) {
        ArmorStand self = (ArmorStand) (Object) this;
        EntityItems.popAtScale(self, level, pos, EntityItems.stamp(self, stack));
    }

    @Redirect(method = "brokenByAnything", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private void gb$r7eWornItem(Level level, BlockPos pos, ItemStack stack) {
        EntityItems.popAtScale((ArmorStand) (Object) this, level, pos, stack);
    }
}
