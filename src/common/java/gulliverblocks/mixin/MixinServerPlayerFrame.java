package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A framed server player's damage is deferred at the outermost override, so every player rule runs once, in the world (D115). */
@Mixin(ServerPlayer.class)
public abstract class MixinServerPlayerFrame {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void gb$p3bDeferHurt(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        if (ScaleFrame.deferHurt((ServerPlayer) (Object) this, source, damage)) cir.setReturnValue(false);
    }
}
