package gulliverblocks.mixin.client;

import gulliverblocks.common.ParticleRemap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While a contained block's animateTick is being forwarded (see ParticleRemap),
 * remap the particle it spawns from the host's [0,1] cube into the entry's real
 * scaled sub-region, so scaled torches/furnaces/etc. emit their particles at the
 * right place and size. Both public addParticle overloads funnel through the
 * private doAddParticle, so hooking that one point covers all of them.
 */
@Mixin(ClientLevel.class)
public abstract class MixinClientLevelParticles {

    @Inject(method = "doAddParticle", at = @At("HEAD"), cancellable = true)
    private void gulliverblocks$remapParticle(ParticleOptions options, boolean force, boolean decreased,
                                              double x, double y, double z,
                                              double dx, double dy, double dz, CallbackInfo ci) {
        ParticleRemap.Frame f = ParticleRemap.active();
        if (f == null) return;
        double nx = f.tx(x), ny = f.ty(y), nz = f.tz(z);
        double s = f.scale();
        ClientLevel self = (ClientLevel) (Object) this;
        ParticleRemap.suspend(() ->
                self.addParticle(options, force, decreased, nx, ny, nz, dx * s, dy * s, dz * s));
        ci.cancel();
    }
}
