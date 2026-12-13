package gulliverblocks.mixin.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The pitch the engine plays a sound at (the item check, D532). */
@Mixin(SoundEngine.class)
public interface SoundEngineAccessorR13 {
    @Invoker("calculatePitch")
    float gb$r13CalculatePitch(SoundInstance sound);
}
