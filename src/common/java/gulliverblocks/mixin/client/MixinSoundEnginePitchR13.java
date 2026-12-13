package gulliverblocks.mixin.client;

import gulliverblocks.client.WidePitch;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A lattice's sound plays at its real pitch, 1/8 to 8 (D532). */
@Mixin(SoundEngine.class)
public abstract class MixinSoundEnginePitchR13 {
    @Inject(method = "calculatePitch", at = @At("HEAD"), cancellable = true)
    private void gb$r13Pitch(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        Float pitch = WidePitch.pitch(sound);
        if (pitch != null) cir.setReturnValue(pitch);
    }
}
