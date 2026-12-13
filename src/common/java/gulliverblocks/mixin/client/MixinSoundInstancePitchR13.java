package gulliverblocks.mixin.client;

import gulliverblocks.client.WidePitch;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sound made for a lattice remembers it: its pitch isn't clamped to vanilla's octave (D532). */
@Mixin(AbstractSoundInstance.class)
public abstract class MixinSoundInstancePitchR13 implements WidePitch.Wide {
    @Unique
    private boolean gb$r13WidePitch;

    @Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/sounds/SoundSource;Lnet/minecraft/util/RandomSource;)V", at = @At("RETURN"))
    private void gb$r13Made(CallbackInfo ci) {
        gb$r13WidePitch = WidePitch.on;
        if (WidePitch.made != null) WidePitch.made.add((SoundInstance) this);
    }

    @Override
    public boolean gb$r13Wide() {
        return gb$r13WidePitch;
    }
}
