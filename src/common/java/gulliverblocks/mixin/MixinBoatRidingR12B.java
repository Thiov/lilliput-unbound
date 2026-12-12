package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Boats by size (round 12, play-test 8). D438: a boat smaller than a body doesn't seat it: a click on it does what a
 * click on a full boat does, on both sides (nothing, or a chest boat's chest), so the client never shows a boarding
 * the server refuses; a mob too big for it is pushed like one too wide for it (MixinBoatFrame's space check). D440:
 * a scaled boat touches bodies in its own units: the zone it pushes and picks up from is its box widened by 0.2 of
 * its blocks, as the server's boat (framed) always measured it; the client's unsteered boat measured world blocks, so
 * a 1/8 boat pushed a player away from 0.2 blocks off, more than its own width; and its push is vanilla's in its
 * units with each side's share by the bodies' sizes ({@link Riding#pushAtScale}).
 */
@Mixin(AbstractBoat.class)
public abstract class MixinBoatRidingR12B {
    @Inject(method = "canAddPassenger", at = @At("RETURN"), cancellable = true)
    private void gb$r12bSeatBySize(Entity passenger, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !Riding.fits(passenger, (Entity) (Object) this)) cir.setReturnValue(false);
    }

    @Redirect(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSecondaryUseActive()Z"))
    private boolean gb$r12bTooSmallToBoard(Player player) {
        return player.isSecondaryUseActive() || !Riding.fits(player, (Entity) (Object) this);
    }

    /**
     * A scaled boat is a platform whose watchers get its exact position (D440), as vanilla's happy ghast while it
     * stands still: a quantized one put its box up to 1/8192 block below the server's, a body landing on it stood
     * inside the server's box, and the server sent it back up again and again (play-test 8: "jitters and gets stuck").
     */
    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$r12bExactPlatform(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide() && gulliverblocks.frame.Matter.lattice(self) != 0) self.setRequiresPrecisePosition(true);
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void gb$r12bPushAtScale(Entity other, CallbackInfo ci) {
        if (Riding.pushAtScale((Entity) (Object) this, other)) ci.cancel();
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
    private AABB gb$r12bContactZone(AABB box, double x, double y, double z) {
        double u = Riding.contactUnit((Entity) (Object) this);
        return u == 1.0D ? box.inflate(x, y, z) : box.inflate(x * u, y * u, z * u);
    }
}
