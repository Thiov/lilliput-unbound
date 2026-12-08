package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Non-living bodies run their whole tick in their Scale Frame (DESIGN.md 7,
 * Appendix A; D111): item entities (gravity, floating, push-out of blocks,
 * resting), falling blocks (the fall and the landing, which places the block
 * into the frame's lattice, 8.2), boats (status, floating, ground friction)
 * and minecarts (rail movement). What they do to other entities steps out
 * of the frame (MixinBoatFrame, MixinMinecartBehaviorFrame).
 *
 * P3 rest (D140, D141): projectiles (arrows and tridents, thrown items,
 * fireballs and wind charges) fly, and primed TNT falls, in the frame too;
 * their entity hits and TNT's explosion step out (MixinProjectileFrame,
 * MixinPrimedTntFrame).
 */
@Mixin({ItemEntity.class, FallingBlockEntity.class, AbstractBoat.class, AbstractMinecart.class,
        AbstractArrow.class, ThrowableProjectile.class, AbstractHurtingProjectile.class, PrimedTnt.class})
public abstract class MixinBodyTickFrame {
    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$p3bTickEnter(CallbackInfo ci) {
        ScaleFrame.enterBody((Entity) (Object) this);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$p3bTickExit(CallbackInfo ci) {
        ScaleFrame.exit((Entity) (Object) this);
    }
}
