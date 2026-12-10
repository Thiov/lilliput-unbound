package gulliverblocks.mixin.client;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The local player's whole movement step runs in its Scale Frame (R5
 * frames, D256): besides the regions every living body has
 * (MixinLivingEntityFrame: the base tick and {@code LivingEntity.aiStep},
 * which nest inside this one), the client-only part of
 * {@code LocalPlayer.aiStep} holds absolute numbers too: the push out of
 * blocks, sinking with the sneak key, flying up and down, the crouch and
 * sprint checks against blocks.
 */
@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayerFrame {
    @Inject(method = "aiStep", at = @At("HEAD"))
    private void gb$r5fAiStepEnter(CallbackInfo ci) {
        ScaleFrame.enter((LocalPlayer) (Object) this);
    }

    @Inject(method = "aiStep", at = @At("RETURN"))
    private void gb$r5fAiStepExit(CallbackInfo ci) {
        ScaleFrame.exit((LocalPlayer) (Object) this);
    }
}
