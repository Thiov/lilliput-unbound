package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientProjectiles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The particles a projectile of a scale makes in its own client tick (an arrow's crits, a rocket's trail) are its size (round 6, D345). */
@Mixin(ClientLevel.class)
public abstract class MixinClientLevelProjectileR6P {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"))
    private void gb$r6pTickBegin(Entity entity, CallbackInfo ci) {
        ClientProjectiles.begin(entity);
    }

    @Inject(method = "tickNonPassenger", at = @At("RETURN"))
    private void gb$r6pTickEnd(Entity entity, CallbackInfo ci) {
        ClientProjectiles.end();
    }
}
