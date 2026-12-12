//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
import net.minecraft.client.multiplayer.ClientExplosionTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A scaled explosion's block particles run in a tracker of its size (round 7, D379). */
@Mixin(ClientExplosionTracker.class)
public abstract class MixinClientExplosionTrackerR7E {
    @Inject(method = "track", at = @At("HEAD"), cancellable = true)
    private void gb$r7eTrackScaled(Vec3 center, float radius, int blockCount, WeightedList<ExplosionParticleInfo> blockParticles, CallbackInfo ci) {
        if (ScaledParticles.track((ClientExplosionTracker) (Object) this, center, radius, blockCount, blockParticles)) ci.cancel();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$r7eTickScaled(ClientLevel level, CallbackInfo ci) {
        ScaledParticles.tickTrackers((ClientExplosionTracker) (Object) this, level);
    }
}
//#endif
