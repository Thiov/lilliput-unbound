package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticePlayerScenario;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla continues a held attack only with a grabbed mouse; the player
 * scenario (round 5) holds the attack key in a window that may not have the
 * focus. Does nothing unless the scenario is holding attack.
 */
@Mixin(MouseHandler.class)
public abstract class MixinMouseHandlerPlaytest {
    @Inject(method = "isMouseGrabbed", at = @At("HEAD"), cancellable = true)
    private void gb$r5Grabbed(CallbackInfoReturnable<Boolean> cir) {
        if (LatticePlayerScenario.holdingAttack) cir.setReturnValue(true);
    }
}
