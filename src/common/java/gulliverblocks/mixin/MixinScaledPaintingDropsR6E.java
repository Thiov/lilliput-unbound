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
    //#if MC >= 26.3
    @ModifyArg(method = "dropItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/decoration/painting/Painting;spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"),
            index = 1)
    private ItemStack gb$r6ePaintingItem(ItemStack stack) {
        return EntityItems.stamp((Entity) (Object) this, stack);
    }
    //#elif MC >= 1.21.2
    //$$ /** Before 26.3 the painting drops its item by its item type: the stack is made here. */
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "dropItem", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/decoration/painting/Painting;spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    //$$ private net.minecraft.world.entity.item.ItemEntity gb$r6ePaintingItem(Painting self, net.minecraft.server.level.ServerLevel level,
    //$$                                                                      net.minecraft.world.level.ItemLike item) {
    //$$     return self.spawnAtLocation(level, EntityItems.stamp(self, new ItemStack(item)));
    //$$ }
    //#else
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "dropItem", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/decoration/painting/Painting;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    //$$ private net.minecraft.world.entity.item.ItemEntity gb$r6ePaintingItem(Painting self, net.minecraft.world.level.ItemLike item) {
    //$$     return self.spawnAtLocation(EntityItems.stamp(self, new ItemStack(item)));
    //$$ }
    //#endif
}
