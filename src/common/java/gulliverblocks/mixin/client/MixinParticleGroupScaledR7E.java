package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What a particle of a scaled effect makes in its tick (puffs of an emitter, sparks of a firework) is anchored at it (round 7, D379). */
@Mixin(ParticleGroup.class)
public abstract class MixinParticleGroupScaledR7E {
    @Inject(method = "tickParticle", at = @At("HEAD"))
    private void gb$r7eTickIn(Particle particle, CallbackInfo ci) {
        ScaledParticles.enter(particle);
    }

    @Inject(method = "tickParticle", at = @At("RETURN"))
    private void gb$r7eTickOut(Particle particle, CallbackInfo ci) {
        ScaledParticles.exit(particle);
    }
}
