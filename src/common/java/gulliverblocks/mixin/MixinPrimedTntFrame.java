package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Primed TNT falls, slides and bounces in its Scale Frame
 * (MixinBodyTickFrame), but explodes in the world: its power is already in
 * world units (P5's export: 4 x 2^k, saved with the entity), and the blast
 * reaches every lattice from there (P3 rest, D141).
 */
@Mixin(PrimedTnt.class)
public abstract class MixinPrimedTntFrame {
    @Shadow
    protected abstract void explode();

    @Inject(method = "explode", at = @At("HEAD"), cancellable = true)
    private void gb$p3cExplodeInWorld(CallbackInfo ci) {
        PrimedTnt self = (PrimedTnt) (Object) this;
        if (ScaleFrame.activeFrame(self) == null) return;
        ScaleFrame.outside(self, this::explode);
        ci.cancel();
    }
}
