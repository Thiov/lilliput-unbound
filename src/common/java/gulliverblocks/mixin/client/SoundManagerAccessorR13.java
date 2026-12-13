package gulliverblocks.mixin.client;

import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game's sound engine (the item check, D532). */
@Mixin(SoundManager.class)
public interface SoundManagerAccessorR13 {
    @Accessor("soundEngine")
    SoundEngine gb$r13Engine();
}
