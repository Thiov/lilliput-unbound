//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.frame.Matter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A scaled item entity falls at its scale on the client too (R5 hands
 * timing, D292). The server moves it in its lattice's Scale Frame, where
 * vanilla's 0.04 per tick is 0.04 x 2^k in the world. The client moves item
 * entities itself between the server's position packets (one every 20
 * ticks for an item) and framed nothing: the drop of a 1/8 block, popped up
 * at an eighth of vanilla's speed, was pulled down by the full 0.04 and fell
 * like a stone instead of hopping like a drop.
 */
@Mixin(ItemEntity.class)
public abstract class MixinItemEntityGravityR5T {
    @Inject(method = "getDefaultGravity", at = @At("RETURN"), cancellable = true)
    private void gb$r5tScaledGravity(CallbackInfoReturnable<Double> cir) {
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide()) return;
        int k = Matter.lattice(self);
        if (k != 0) cir.setReturnValue(Math.scalb(cir.getReturnValueD(), k));
    }
}
//#endif
