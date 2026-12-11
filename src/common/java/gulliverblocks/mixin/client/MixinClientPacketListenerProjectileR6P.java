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
        try {
            entity.handleEntityEvent(id);
        } finally {
            ClientProjectiles.end();
        }
    }
}
