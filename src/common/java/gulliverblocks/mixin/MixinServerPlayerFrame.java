package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A framed server player's damage is deferred at the outermost override, so every player rule runs once, in the world (D115). */
//#if MC >= 1.20.5
@Mixin(ServerPlayer.class)
//#else
//$$ @Mixin(net.minecraft.world.entity.player.Player.class) // the statistics are the player's own there, on both sides
//#endif
public abstract class MixinServerPlayerFrame {
    //#if MC >= 1.21.2
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void gb$p3bDeferHurt(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$p3bDeferHurt(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (ScaleFrame.deferHurt((ServerPlayer) (Object) this, source, damage)) cir.setReturnValue(false);
    }

    /**
     * Riding statistics count world distance (P3 rest, D142): NeoForge
     * counts them from inside the vehicle's packet move, which runs in the
     * vehicle's frame.
     */
    @ModifyVariable(method = "checkRidingStatistics", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double gb$p3cRidingX(double dx) {
        return gb$p3cRiding(dx);
    }

    @ModifyVariable(method = "checkRidingStatistics", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double gb$p3cRidingY(double dy) {
        return gb$p3cRiding(dy);
    }

    @ModifyVariable(method = "checkRidingStatistics", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private double gb$p3cRidingZ(double dz) {
        return gb$p3cRiding(dz);
    }

    @org.spongepowered.asm.mixin.Unique
    private double gb$p3cRiding(double d) {
        ScaleFrame.State s = ScaleFrame.activeFrame(((net.minecraft.world.entity.Entity) (Object) this).getRootVehicle());
        return s == null ? d : Math.scalb(d, s.lattice());
    }
}
