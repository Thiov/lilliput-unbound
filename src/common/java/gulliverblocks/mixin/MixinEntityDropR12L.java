package gulliverblocks.mixin;

import gulliverblocks.matter.DropVelocity;
//#if MC >= 1.21.2
import net.minecraft.server.level.ServerLevel;
//#endif
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What an entity drops where it stands (mob loot, equipment, a sheared sheep's wool, a laid egg, an item frame's item)
 * counts from the entity's size (round 12, D436): the item's spawn speed is vanilla's in the smaller of the item's and
 * the entity's units, and a fixed offset vanilla gives from the feet is in the entity's units where its work says so
 * (MixinShearOffsetsR12L).
 */
//#if MC >= 1.21.2
@Mixin(Entity.class)
public abstract class MixinEntityDropR12L {
    @Inject(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"))
    private void gb$r12lDropBegin(ServerLevel level, ItemStack stack, Vec3 offset, CallbackInfoReturnable<ItemEntity> cir) {
        DropVelocity.begin((Entity) (Object) this);
    }

    @Inject(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("RETURN"))
    private void gb$r12lDropEnd(ServerLevel level, ItemStack stack, Vec3 offset, CallbackInfoReturnable<ItemEntity> cir) {
        DropVelocity.end();
    }

    @ModifyVariable(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), argsOnly = true)
    private Vec3 gb$r12lDropOffset(Vec3 offset) {
        return DropVelocity.offset((Entity) (Object) this, offset);
    }
}
//#else
//$$ @Mixin(Entity.class)
//$$ public abstract class MixinEntityDropR12L {
//$$     // before 1.21.2 the drop is spawnAtLocation(stack, offsetY): its offset is a height
//$$     @Inject(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"))
//$$     private void gb$r12lDropBegin(ItemStack stack, float offset, CallbackInfoReturnable<ItemEntity> cir) {
//$$         DropVelocity.begin((Entity) (Object) this);
//$$     }
//$$
//$$     @Inject(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
//$$     private void gb$r12lDropEnd(ItemStack stack, float offset, CallbackInfoReturnable<ItemEntity> cir) {
//$$         DropVelocity.end();
//$$     }
//$$
//$$     @ModifyVariable(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;",
//$$             at = @At("HEAD"), argsOnly = true)
//$$     private float gb$r12lDropOffset(float offset) {
//$$         return (float) DropVelocity.offset((Entity) (Object) this, new Vec3(0.0D, offset, 0.0D)).y;
//$$     }
//$$ }
//#endif
