package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A framed boat finds the bodies around it through the Entity Window (a box
 * in frame units, mapped to the world), but what it then does to them,
 * taking them aboard or pushing them, happens in world units outside the
 * frame (DESIGN.md 7.3; D112).
 */
@Mixin(AbstractBoat.class)
public abstract class MixinBoatFrame {
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;startRiding(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean gb$p3bBoardOutside(Entity rider, Entity boat) {
        if (ScaleFrame.activeFrame(boat) == null) return rider.startRiding(boat);
        boolean[] ok = new boolean[1];
        ScaleFrame.outside(boat, () -> ok[0] = rider.startRiding(boat));
        return ok[0];
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;push(Lnet/minecraft/world/entity/Entity;)V"))
    private void gb$p3bPushOutside(AbstractBoat boat, Entity other) {
        if (ScaleFrame.activeFrame(boat) == null) boat.push(other);
        else ScaleFrame.outside(boat, () -> boat.push(other));
    }

    /**
     * The other body's width is the world's, the framed boat's its frame's: compare both in frame units. A body bigger
     * than the boat by size (round 12, D438) has no room in it either: the boat pushes it instead of taking it aboard.
     */
    @Inject(method = "hasEnoughSpaceFor", at = @At("HEAD"), cancellable = true)
    private void gb$p3bSpaceInFrame(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!gulliverblocks.frame.Riding.fits(entity, boat)) {
            cir.setReturnValue(false);
            return;
        }
        ScaleFrame.State s = ScaleFrame.activeFrame(boat);
        if (s != null && ScaleFrame.activeFrame(entity) == null)
            cir.setReturnValue(Math.scalb(entity.getBbWidth(), -s.lattice()) < boat.getBbWidth());
    }
}
