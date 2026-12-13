package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.PortalParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A portal particle starts up to one block above its portal block: one block of the portal's own size (D530). */
@Mixin(PortalParticle.class)
public abstract class MixinPortalParticleR13 extends Particle {
    private MixinPortalParticleR13(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$r13Above(CallbackInfo ci) {
        float s = ((ScaledParticles.Tree) this).gb$r7eTree();
        if (s != 1.0F && !removed) y -= (1.0F - s) * (1.0F - (float) age / lifetime);
    }
}
