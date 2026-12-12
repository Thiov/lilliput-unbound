package gulliverblocks.mixin;

import gulliverblocks.matter.DropVelocity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A body's hand drop (Q) and spill (death, equipment) at its size (round 12, D436): the item leaves the hand at
 * vanilla's 0.3 below the eyes in the body's units, and flies at vanilla's speed in the smaller of the body's and the
 * item's units (the item remembers its dropper; the speed is set when it enters the world).
 */
//#if MC >= 1.21.2
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityDropR12L {
    @Inject(method = "createItemStackToDrop", at = @At("HEAD"))
    private void gb$r12lHandBegin(ItemStack stack, boolean randomly, boolean thrownFromHand, CallbackInfoReturnable<ItemEntity> cir) {
        DropVelocity.begin((LivingEntity) (Object) this);
    }

    @Inject(method = "createItemStackToDrop", at = @At("RETURN"))
    private void gb$r12lHandEnd(ItemStack stack, boolean randomly, boolean thrownFromHand, CallbackInfoReturnable<ItemEntity> cir) {
        DropVelocity.end();
        ItemEntity item = cir.getReturnValue();
        if (item != null) item.setPos(item.getX(), DropVelocity.handY((LivingEntity) (Object) this, item.getY()), item.getZ());
    }
}
//#else
//$$ // before 1.21.2 only a player drops from its hand: Player.drop makes the item (ServerPlayer's adds it after)
//$$ @Mixin(net.minecraft.world.entity.player.Player.class)
//$$ public abstract class MixinLivingEntityDropR12L {
//$$     @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"))
//$$     private void gb$r12lHandBegin(ItemStack stack, boolean randomly, boolean thrownFromHand, CallbackInfoReturnable<ItemEntity> cir) {
//$$         DropVelocity.begin((LivingEntity) (Object) this);
//$$     }
//$$
//$$     @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
//$$     private void gb$r12lHandEnd(ItemStack stack, boolean randomly, boolean thrownFromHand, CallbackInfoReturnable<ItemEntity> cir) {
//$$         DropVelocity.end();
//$$         ItemEntity item = cir.getReturnValue();
//$$         if (item != null) item.setPos(item.getX(), DropVelocity.handY((LivingEntity) (Object) this, item.getY()), item.getZ());
//$$     }
//$$ }
//#endif
