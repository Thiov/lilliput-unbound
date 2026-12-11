package gulliverblocks.mixin.projectile;

import gulliverblocks.network.ProjectilePayloads;
import gulliverblocks.platform.Services;
import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player who starts seeing a projectile of a scale learns its lattice right after the entity itself (round 6,
 * D345): the client draws it, its trail and its impact at that size.
 */
@Mixin(ServerEntity.class)
public abstract class MixinServerEntityScaleR6P {
    @Shadow
    @Final
    private Entity entity;

    @Inject(method = "addPairing", at = @At("RETURN"))
    private void gb$r6pSendScale(ServerPlayer player, CallbackInfo ci) {
        if (!(entity instanceof Projectile) || player.connection == null) return;
        int k = ProjectileScale.lattice(entity);
        if (k != 0) Services.platform().sendToPlayer(player, new ProjectilePayloads.Scale(entity.getId(), entity.getUUID(), k));
    }
}
