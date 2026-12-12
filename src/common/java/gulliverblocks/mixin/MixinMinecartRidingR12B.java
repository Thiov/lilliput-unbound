package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A minecart smaller than a body doesn't seat it (round 12, D438): a click on it does what a click on a taken cart
 * does, on both sides.
 */
@Mixin(Minecart.class)
public abstract class MixinMinecartRidingR12B {
    @Redirect(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSecondaryUseActive()Z"))
    private boolean gb$r12bTooSmallToBoard(Player player) {
        return player.isSecondaryUseActive() || !Riding.fits(player, (Entity) (Object) this);
    }
}
