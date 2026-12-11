package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every particle that enters the engine inside a scaled effect is taken into it (round 7, D379). */
@Mixin(ParticleEngine.class)
public abstract class MixinParticleEngineScaledR7E {
    @Inject(method = "createParticle", at = @At("HEAD"))
    private void gb$r7eCreating(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
                                CallbackInfoReturnable<Particle> cir) {
        ScaledParticles.creating(true);
    }

    @Inject(method = "createParticle", at = @At("RETURN"))
    private void gb$r7eCreated(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
                               CallbackInfoReturnable<Particle> cir) {
        ScaledParticles.creating(false);
    }

    @Inject(method = "add", at = @At("HEAD"))
    private void gb$r7eAdopt(Particle p, CallbackInfo ci) {
        ScaledParticles.adopt(p);
    }
}
