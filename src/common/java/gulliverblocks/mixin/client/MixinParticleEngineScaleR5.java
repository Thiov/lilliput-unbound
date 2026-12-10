package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientLatticeLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A particle made for a lattice block is drawn at the lattice's scale (D287): set by ClientLatticeLevel around the call. */
@Mixin(ParticleEngine.class)
public abstract class MixinParticleEngineScaleR5 {
    @Inject(method = "createParticle", at = @At("RETURN"))
    private void gb$r5ScaleParticle(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
                                    CallbackInfoReturnable<Particle> cir) {
        float s = ClientLatticeLevel.particleScale;
        Particle p = cir.getReturnValue();
        if (s != 1.0F && p != null) p.scale(s);
    }
}
