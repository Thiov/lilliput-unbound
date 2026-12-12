package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Riding by size (round 12, play-test 8; D438, D439): a body only rides a vehicle of its own size or bigger
 * ({@link Riding#fits}). Every ride that isn't forced asks: a player clicking a boat, a cart or a mount, a boat or a
 * cart picking up a mob it touches, a mob mounting another. Forced rides (an operator's {@code /ride}, a ride loaded
 * with its chunk, the client seating a passenger the server sent) are left alone, as Gulliver leaves them. A rider
 * that outgrows its vehicle is put off on the server, unless its ride was forced.
 */
@Mixin(Entity.class)
public abstract class MixinEntityRidingR12B {
    /** The current ride was forced: the size rule doesn't apply to it. */
    @Unique
    private boolean gb$r12bForcedRide;

    //#if MC >= 1.21.2
    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At("HEAD"), cancellable = true)
    private void gb$r12bRideBySize(Entity vehicle, boolean force, boolean sendEvents, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ // before 1.21.2 a ride is started with the force flag alone
    //$$ @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$r12bRideBySize(Entity vehicle, boolean force, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (force || Riding.fits((Entity) (Object) this, vehicle)) return;
        Riding.refused++;
        cir.setReturnValue(false);
    }

    //#if MC >= 1.21.2
    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At("RETURN"))
    private void gb$r12bNoteForced(Entity vehicle, boolean force, boolean sendEvents, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("RETURN"))
    //$$ private void gb$r12bNoteForced(Entity vehicle, boolean force, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (cir.getReturnValueZ()) gb$r12bForcedRide = force;
    }

    @Inject(method = "removeVehicle", at = @At("HEAD"))
    private void gb$r12bClearForced(CallbackInfo ci) {
        gb$r12bForcedRide = false;
    }

    /** A rider grown too big for its vehicle gets off (the server decides; the client follows its passenger packets). */
    @Inject(method = "rideTick", at = @At("HEAD"))
    private void gb$r12bOutgrown(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (gb$r12bForcedRide || self.level().isClientSide()) return;
        Entity vehicle = self.getVehicle();
        if (vehicle != null && !Riding.fits(self, vehicle)) self.stopRiding();
    }
}
