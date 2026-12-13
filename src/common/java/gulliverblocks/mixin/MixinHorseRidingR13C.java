package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A horse, donkey, mule or llama smaller than a body doesn't seat it (round 12, D438), and the click on it does nothing on either side
 * (round 13, D468): the client answered it with a ride and an arm swing the server then refused. Its food, its gear and
 * its inventory stay as they are (they come before the ride).
 */
@Mixin(AbstractHorse.class)
public abstract class MixinHorseRidingR13C {
    @Inject(method = "mobInteract", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/equine/AbstractHorse;doPlayerRide(Lnet/minecraft/world/entity/player/Player;)V"))
    private void gb$r13cHorseTooSmall(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!Riding.fits(player, (Entity) (Object) this)) cir.setReturnValue(InteractionResult.PASS);
    }
}
