package gulliverblocks.mixin.projectile;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.projectile.LlamaSpit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sized llama's spit (born at its body lattice, D345, D349) flies in its lattice's Scale Frame, like other projectiles (D140). */
@Mixin(LlamaSpit.class)
public abstract class MixinLlamaSpitScaleR6P {
    @Unique
    private boolean gb$r6pFramed;

    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$r6pTickEnter(CallbackInfo ci) {
        LlamaSpit self = (LlamaSpit) (Object) this;
        gb$r6pFramed = !self.level().isClientSide() && ScaleFrame.enterBody(self);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$r6pTickExit(CallbackInfo ci) {
        if (!gb$r6pFramed) return;
        gb$r6pFramed = false;
        ScaleFrame.exit((LlamaSpit) (Object) this);
    }
}
