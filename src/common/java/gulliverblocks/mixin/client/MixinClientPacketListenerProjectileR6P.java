package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientProjectiles;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The impact particles a projectile of a scale shows on an entity event (a snowball's puff, an egg's shell) are its size (round 6, D345). */
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListenerProjectileR6P {
    @Redirect(method = "handleEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;handleEntityEvent(B)V"))
    private void gb$r6pEventAtSize(Entity entity, byte id) {
        ClientProjectiles.begin(entity);
        // R7 (D379): what the event makes (a firework's burst and its sparks, an egg's shell) is anchored at the
        // projectile and spreads at its size too
        float s = ClientProjectiles.particleScale(entity);
        if (s != 1.0F) gulliverblocks.client.ScaledParticles.begin(s, true, entity.position(), entity.position());
        try {
            entity.handleEntityEvent(id);
        } finally {
            if (s != 1.0F) gulliverblocks.client.ScaledParticles.end();
            ClientProjectiles.end();
        }
    }
}
