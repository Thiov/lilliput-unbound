package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientProjectiles;
import gulliverblocks.client.ScaledParticles;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A scaled lingering cloud's particles are its size: speed and size x 2^k over its (already scaled) radius (round 7, D379). */
@Mixin(AreaEffectCloud.class)
public abstract class MixinAreaEffectCloudParticlesR7E {
    @Unique
    private boolean gb$r7eScaled() {
        AreaEffectCloud self = (AreaEffectCloud) (Object) this;
        return self.level().isClientSide() && ClientProjectiles.lattice(self) != 0;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$r7eCloudIn(CallbackInfo ci) {
        if (gb$r7eScaled())
            ScaledParticles.begin((float) Math.scalb(1.0D, ClientProjectiles.lattice((AreaEffectCloud) (Object) this)), false, Vec3.ZERO, Vec3.ZERO);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$r7eCloudOut(CallbackInfo ci) {
        if (gb$r7eScaled()) ScaledParticles.end();
    }
}
