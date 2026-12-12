package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A TNT minecart of lattice k explodes with vanilla's power in its own
 * units (4 plus up to 7.5 by its speed in its own blocks per tick), which
 * is that power x 2^k in the world (DESIGN.md 8.5; P3 rest, D141). Inside
 * its frame the lattice level turns the blast into a world explosion
 * (LatticeLevel.explode); set off from outside (a burning arrow, another
 * blast) the speed and the power are converted here.
 */
@Mixin(MinecartTNT.class)
public abstract class MixinMinecartTntFrame {
    @Shadow
    protected abstract void explode(DamageSource damageSource, double speedSqr);

    /** The lattice whose units apply when the cart is not in its frame right now, else 0. */
    @Unique
    private int gb$p3cOutsideLattice() {
        MinecartTNT self = (MinecartTNT) (Object) this;
        return ScaleFrame.activeFrame(self) != null ? 0 : ScaleFrame.latticeOf(self);
    }

    @ModifyVariable(method = "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V", at = @At("HEAD"), argsOnly = true)
    private double gb$p3cSpeedInOwnUnits(double speedSqr) {
        int k = gb$p3cOutsideLattice();
        return k == 0 ? speedSqr : Math.scalb(speedSqr, -2 * k);
    }

    //#if MC >= 1.21.2
    @ModifyArg(method = "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V", index = 6, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)V"))
    //#else
    //$$ @ModifyArg(method = "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V", index = 6, at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"))
    //#endif
    private float gb$p3cPowerInWorldUnits(float power) {
        int k = gb$p3cOutsideLattice();
        return k == 0 ? power : (float) Math.scalb((double) power, k);
    }

    /** Whether a fall sets the cart off was decided in its frame (3 of its own blocks); the fall replayed in world blocks only reaches the riders. */
    //#if MC >= 1.21.2
    @Redirect(method = "causeFallDamage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/minecart/MinecartTNT;explode(Lnet/minecraft/world/damagesource/DamageSource;D)V"))
    private void gb$p3cNoSecondBlast(MinecartTNT self, DamageSource source, double speedSqr) {
        if (!ScaleFrame.replayingFall()) explode(source, speedSqr);
    }
    //#else
    //$$ @Redirect(method = "causeFallDamage", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/vehicle/minecart/MinecartTNT;explode(D)V"))
    //$$ private void gb$p3cNoSecondBlast(MinecartTNT self, double speedSqr) {
    //$$     if (!ScaleFrame.replayingFall()) explode(null, speedSqr);
    //$$ }
    //#endif
}
