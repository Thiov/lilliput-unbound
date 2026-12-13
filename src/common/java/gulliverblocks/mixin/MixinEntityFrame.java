package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
//#if MC >= 1.20.5
import net.minecraft.world.entity.PortalProcessor;
//#endif
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every entity carries its Scale Frame state (DESIGN.md 7.3); dimensions of
 * a framed body are its frame's, and fluid heights (measured in the frame)
 * read in world units outside it.
 */
@Mixin(Entity.class)
public abstract class MixinEntityFrame implements ScaleFrame.Body {
    @Unique
    private ScaleFrame.@Nullable State gb$frameState;

    @Override
    public ScaleFrame.@Nullable State gb$frame() {
        return gb$frameState;
    }

    @Override
    public ScaleFrame.State gb$frameOrCreate() {
        if (gb$frameState == null) gb$frameState = new ScaleFrame.State();
        return gb$frameState;
    }

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void gb$frameDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        //#if MC < 1.20.5
        //$$ if ((Object) this instanceof net.minecraft.world.entity.LivingEntity) return; // a living body's dimensions ask these and are scaled after
        //#endif
        EntityDimensions d = ScaleFrame.bodyDimensions((Entity) (Object) this, cir.getReturnValue());
        if (d != null) cir.setReturnValue(d);
    }

    //#if MC >= 1.20.5
    @Shadow
    public @Nullable PortalProcessor portalProcess;

    @Shadow
    protected abstract void handlePortal();
    //#else
    //$$ @Shadow
    //$$ protected boolean isInsidePortal;
    //$$
    //$$ @Shadow
    //$$ protected abstract void handleNetherPortal();
    //#endif

    /**
     * A fall of a framed non-living body (a boat, a minecart) reaches its
     * passengers after the frame, in world units (D47; living bodies defer
     * their own before this is reached).
     */
    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$p3bDeferFall(double fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ private void gb$p3bDeferFall(float fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (ScaleFrame.deferFall((Entity) (Object) this, fallDistance, damageModifier, source)) cir.setReturnValue(false);
    }

    /**
     * Portal travel is a matter of the world, never of a lattice level
     * (D114): a framed body standing in a portal runs its portal step
     * outside the frame, with the portal's position in world blocks.
     */
    //#if MC >= 1.20.5
    @Inject(method = "handlePortal", at = @At("HEAD"), cancellable = true)
    private void gb$p3bPortalOutside(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (portalProcess == null || ScaleFrame.activeFrame(self) == null) return;
        ScaleFrame.outside(self, this::handlePortal);
    //#else
    //$$ @Inject(method = "handleNetherPortal", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$p3bPortalOutside(CallbackInfo ci) {
    //$$     Entity self = (Entity) (Object) this;
    //$$     if (!isInsidePortal || ScaleFrame.activeFrame(self) == null) return;
    //$$     ScaleFrame.outside(self, this::handleNetherPortal);
    //#endif
        ci.cancel();
    }

    /**
     * A framed vehicle places its riders in the world (P3 rest, D142): the
     * riders are not framed, and the seat is the vehicle's world position
     * plus offsets in world units (NeoForge re-seats the player inside the
     * vehicle's packet move; a framed boat or minecart does so in its tick).
     */
    @Inject(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V", at = @At("HEAD"), cancellable = true)
    private void gb$p3cSeatInWorld(Entity passenger, Entity.MoveFunction moveFunction, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (ScaleFrame.activeFrame(self) == null || ScaleFrame.activeFrame(passenger) != null) return;
        ScaleFrame.outside(self, () -> {
            //#if MC >= 1.20.5
            Vec3 seat = self.getPassengerRidingPosition(passenger);
            Vec3 offset = passenger.getVehicleAttachmentPoint(self);
            moveFunction.accept(passenger, seat.x - offset.x, seat.y - offset.y, seat.z - offset.z);
            //#else
            //$$ ((EntityRideInvokerClassic) self).gb$positionRider(passenger, moveFunction);
            //#endif
        });
        ci.cancel();
    }

    //#if MC >= 1.20.5
    @ModifyVariable(method = "setAsInsidePortal", at = @At("HEAD"), argsOnly = true)
    //#else
    //$$ @ModifyVariable(method = "handleInsidePortal", at = @At("HEAD"), argsOnly = true)
    //#endif
    private BlockPos gb$p3bPortalPos(BlockPos pos) {
        ScaleFrame.State s = ScaleFrame.activeFrame((Entity) (Object) this);
        if (s == null || s.frameLevel() == null) return pos;
        // the portal block itself, for a portal of the body's lattice (P3 rest, D143): the one the portal step takes (the first of a tick)
        //#if MC >= 1.21.2
        if (portalProcess == null || !portalProcess.isInsidePortalThisTick()) ScaleFrame.recordPortal((Entity) (Object) this, pos);
        //#else
        //$$ // before 1.21.2 the portal step takes the last portal block of the tick (vanilla updates its entry every time)
        //$$ ScaleFrame.recordPortal((Entity) (Object) this, pos);
        //#endif
        return BlockPos.containing(ScaleFrame.toWorld(s.frameLevel(), Vec3.atCenterOf(pos)));
    }

    @Inject(method = "getFluidHeight(Lnet/minecraft/tags/TagKey;)D", at = @At("RETURN"), cancellable = true)
    private void gb$fluidHeight(TagKey<Fluid> type, CallbackInfoReturnable<Double> cir) {
        ScaleFrame.State s = gb$frameState;
        if (s != null && s.lattice() != 0 && !s.active()) cir.setReturnValue(Math.scalb(cir.getReturnValue(), s.lattice()));
    }
}
