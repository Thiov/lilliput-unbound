package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A mob doesn't start using an item more than 8 times its size (round 8, D392; the holding law D310/D376): no eating
 * or drinking, no raised shield, no spear, bow or crossbow draw from goals that call it directly.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityUseR8E {
    @Inject(method = "startUsingItem(Lnet/minecraft/world/InteractionHand;)V", at = @At("HEAD"), cancellable = true)
    private void gb$r8eUseTooBig(InteractionHand hand, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (MobGear.applies(self) && !MobGear.usable(self, self.getItemInHand(hand))) ci.cancel();
    }
}
