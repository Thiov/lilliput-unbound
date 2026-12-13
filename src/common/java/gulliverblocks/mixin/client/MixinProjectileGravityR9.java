//#if MC >= 1.20.5
package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientProjectiles;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A scaled projectile falls on the client as on the server (play-test 7, D405). The server flies a projectile of
 * lattice k in its frame, so in world blocks its gravity is vanilla's times 2^k; the client ticked it with vanilla's,
 * so a 1/8 arrow dropped eight times too steeply out of the shooter's view between the server's position updates
 * (every 20 ticks for arrows) and then jumped back onto the server's path.
 */
@Mixin(Entity.class)
public abstract class MixinProjectileGravityR9 {
    @Inject(method = "getGravity", at = @At("RETURN"), cancellable = true)
    private void gb$r9ScaledGravity(CallbackInfoReturnable<Double> cir) {
        double g = cir.getReturnValueD();
        if (g == 0.0D || !((Object) this instanceof Projectile self) || !self.level().isClientSide()) return;
        int k = ClientProjectiles.lattice(self);
        if (k != 0) cir.setReturnValue(g * Math.scalb(1.0D, k));
    }
}
//#endif
