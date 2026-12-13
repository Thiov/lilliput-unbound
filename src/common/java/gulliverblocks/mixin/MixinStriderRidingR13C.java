package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A saddled strider smaller than a body doesn't seat it (round 12, D438): a click on it does what a sneaking click does, on both
 * sides (round 13, D468), so the client doesn't swing the arm for a ride the server refuses.
 */
@Mixin(Strider.class)
public abstract class MixinStriderRidingR13C {
    @Redirect(method = "mobInteract", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSecondaryUseActive()Z"))
    private boolean gb$r13cStriderTooSmall(Player player) {
        return player.isSecondaryUseActive() || !Riding.fits(player, (Entity) (Object) this);
    }
}
