//#if MC >= 1.20.5
package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientLatticeLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A jukebox of a lattice plays its song in the world at the mapped position, as loud and high as the jukebox is
 * big to the listener (6.7, D327): vanilla hands the song straight to the sound manager at the block's position,
 * which for a client lattice level is a lattice position.
 */
@Mixin(LevelEventHandler.class)
public abstract class MixinLevelEventHandlerJukeboxR6 {
    @Shadow
    @Final
    private ClientLevel level;

    @Redirect(method = "playJukeboxSong", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;forJukeboxSong(Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/client/resources/sounds/SimpleSoundInstance;"))
    private SimpleSoundInstance gb$r6LatticeJukebox(SoundEvent sound, Vec3 pos) {
        if (this.level instanceof ClientLatticeLevel l) return l.jukeboxSong(sound, pos);
        return SimpleSoundInstance.forJukeboxSong(sound, pos);
    }
}
//#endif
