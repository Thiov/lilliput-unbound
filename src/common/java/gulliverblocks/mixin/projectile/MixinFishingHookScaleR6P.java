package gulliverblocks.mixin.projectile;

import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A fishing hook of a scale (round 6, D348): cast from a scaled rod (Projectile.spawnProjectile with the rod), it
 * flies and bobs in its lattice's Scale Frame, so it floats on water of its scale (and on coarser water, which its
 * frame sees through the view) and bites from water of its scale. A hook stuck in a creature follows it in world
 * units (unframed). The line is vanilla's 32 blocks in the hook's units, checked in the world; what it catches
 * comes out at its scale (items stamped, XP by volume, D72) and flies to the angler by vanilla's law in its units.
 *
 * <p>Priority 900: the frame ends before other mods' RETURN callbacks on {@code tick} run (Gulliver's grapple
 * anchors the hook where it stands, in world coordinates).
 */
@Mixin(value = FishingHook.class, priority = 900)
public abstract class MixinFishingHookScaleR6P {
    @Unique
    private boolean gb$r6pFramed;

    @Shadow
    private boolean shouldStopFishing(Player owner) {
        return false;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$r6pTickEnter(CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        gb$r6pFramed = self.getHookedIn() == null && !self.level().isClientSide() && ScaleFrame.enterBody(self);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$r6pTickExit(CallbackInfo ci) {
        if (!gb$r6pFramed) return;
        gb$r6pFramed = false;
        ScaleFrame.exit((FishingHook) (Object) this);
    }

    /** The owner's distance and hands are the world's: the check runs outside the frame. */
    @Inject(method = "shouldStopFishing", at = @At("HEAD"), cancellable = true)
    private void gb$r6pStopInWorld(Player owner, CallbackInfoReturnable<Boolean> cir) {
        FishingHook self = (FishingHook) (Object) this;
        if (ScaleFrame.activeFrame(self) == null) return;
        boolean[] out = new boolean[1];
        ScaleFrame.outside(self, () -> out[0] = shouldStopFishing(owner));
        cir.setReturnValue(out[0]);
    }

    @ModifyConstant(method = "shouldStopFishing", constant = @Constant(doubleValue = 1024.0D))
    private double gb$r6pLine(double sq) {
        return ProjectileScale.lineSq((FishingHook) (Object) this, sq);
    }

    /** The catch and its experience at the hook's scale. */
    @Redirect(method = "retrieve", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean gb$r6pCatch(Level level, Entity e) {
        FishingHook self = (FishingHook) (Object) this;
        int k = ProjectileScale.lattice(self);
        if (k != 0) {
            if (e instanceof ItemEntity item && ItemScale.of(item.getItem()) == 0) item.setItem(ItemScale.with(item.getItem(), k));
            else if (e instanceof ExperienceOrb orb) {
                int v = ProjectileScale.xp(self, orb.getValue());
                if (v <= 0) return false;
                e = new ExperienceOrb(level, orb.getX(), orb.getY(), orb.getZ(), v);
            }
        }
        return level.addFreshEntity(e);
    }

    @Redirect(method = "retrieve", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;setDeltaMovement(DDD)V"))
    private void gb$r6pCatchFlight(ItemEntity item, double x, double y, double z) {
        FishingHook self = (FishingHook) (Object) this;
        Player owner = self.getPlayerOwner();
        if (owner == null || ProjectileScale.lattice(self) == 0) {
            item.setDeltaMovement(x, y, z);
            return;
        }
        Vec3 v = ProjectileScale.catchVelocity(self, owner.getX() - self.getX(), owner.getY() - self.getY(), owner.getZ() - self.getZ());
        item.setDeltaMovement(v);
        gulliverblocks.matter.DropVelocity.settled(item); // already vanilla's law in the hook's units (D436)
    }
}
