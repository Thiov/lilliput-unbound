package gulliverblocks.mixin.client;

import gulliverblocks.common.ScaleMath;
import gulliverblocks.common.SoundScale;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scale a scaled block's sounds at the single point every client sound passes
 * through: pitch by 1/sqrt(scale) and volume (which also sets audible range) by
 * the block's size. Client-only, so it applies once whether the sound was
 * played locally or received from the server — no double-scaling.
 */
@Mixin(ClientLevel.class)
public abstract class MixinClientLevelSound {

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"), cancellable = true)
    private void gulliverblocks$scaleSound(Entity entity, double x, double y, double z,
                                           Holder<SoundEvent> sound, SoundSource source,
                                           float volume, float pitch, long seed, CallbackInfo ci) {
        if (SoundScale.suspended()) return;
        float f = SoundScale.factorFor((Level) (Object) this, x, y, z);
        if (f == 1.0F) return;
        ClientLevel self = (ClientLevel) (Object) this;
        SoundScale.suspend(() -> self.playSeededSound(entity, x, y, z, sound, source,
                volume * ScaleMath.volumeFor(f), pitch * ScaleMath.pitchFor(f), seed));
        ci.cancel();
    }
}
