package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.frame.Surfaces;
import gulliverblocks.frame.TestDrive;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The movement paths of a living body run in its Scale Frame (DESIGN.md 7.3,
 * Appendix A): the base tick (fluid state, swimming, eyes in fluid, in-wall,
 * powder snow, air supply, block-change effects) and the movement part of
 * aiStep (velocity thresholds, jumping, travel with move, collide, step-up,
 * fall handling, block effects, freezing). AI and entity pushing stay in
 * world units; damage taken inside a frame is applied after it.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityFrame {
    @Shadow
    protected abstract void serverAiStep();

    @Shadow
    protected abstract void pushEntities();

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void gb$baseTickEnter(CallbackInfo ci) {
        ScaleFrame.enter((LivingEntity) (Object) this);
    }

    @Inject(method = "baseTick", at = @At("RETURN"))
    private void gb$baseTickExit(CallbackInfo ci) {
        ScaleFrame.exit((LivingEntity) (Object) this);
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void gb$aiStepEnter(CallbackInfo ci) {
        ScaleFrame.enter((LivingEntity) (Object) this);
    }

    @Inject(method = "aiStep", at = @At("RETURN"))
    private void gb$aiStepExit(CallbackInfo ci) {
        ScaleFrame.exit((LivingEntity) (Object) this);
    }

    /** AI goal selection, navigation and controls run in world units. */
    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;serverAiStep()V"))
    private void gb$aiOutside(LivingEntity self) {
        if (ScaleFrame.activeFrame(self) == null) serverAiStep();
        else ScaleFrame.outside(self, this::serverAiStep);
        TestDrive.apply(self);
    }

    /** Entity-to-entity pushing stays in world units (DESIGN.md 7.3). */
    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;pushEntities()V"))
    private void gb$pushOutside(LivingEntity self) {
        if (ScaleFrame.activeFrame(self) == null) pushEntities();
        else ScaleFrame.outside(self, this::pushEntities);
    }

    /** Damage to a framed body is applied after the frame, in the world (Appendix A "Deferred"). */
    //#if MC >= 1.21.2
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void gb$deferHurt(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$deferHurt(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (ScaleFrame.deferHurt((LivingEntity) (Object) this, source, damage)) cir.setReturnValue(false);
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$deferFall(double fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ private void gb$deferFall(float fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (ScaleFrame.deferFall((LivingEntity) (Object) this, fallDistance, damageModifier, source)) cir.setReturnValue(false);
    }

    /** Friction read through covers and splits (D45). */
    //#if MC >= 1.21.2
    @Redirect(method = "travelInAir", at = @At(value = "INVOKE",
    //#else
    //$$ @Redirect(method = "travel", at = @At(value = "INVOKE",
    //#endif
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$frictionSurface(Level level, BlockPos pos) {
        return Surfaces.surface(level, pos, level.getBlockState(pos));
    }

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void gb$frameDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions d = ScaleFrame.bodyDimensions((LivingEntity) (Object) this, cir.getReturnValue());
        if (d != null) cir.setReturnValue(d);
    }
}
