package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A projectile is a body (DESIGN.md 8.4; P3 rest, D140): arrows, tridents,
 * thrown items and fireballs fly their whole tick in their Scale Frame
 * (MixinBodyTickFrame), so the arc, the drag, water and the block they hit
 * are their lattice's: a 1/8 arrow sticks in a 1/8 block. Entities are found
 * through the Entity Window with their boxes mapped into the frame
 * (MixinProjectileUtilFrame), so the hit point is exact where the
 * projectile flies; what the hit then does to the entity happens in the
 * world, in world units, with the projectile stepped out of its frame.
 */
@Mixin(Projectile.class)
public abstract class MixinProjectileFrame {
    @Shadow
    protected abstract void onHitEntity(EntityHitResult hitResult);

    @Shadow
    protected abstract void onHit(HitResult hitResult);

    //#if MC >= 1.21.2
    @Shadow
    private boolean isOutsideOwnerCollisionRange() {
        return false;
    }
    //#else
    //$$ @Shadow
    //$$ private boolean checkLeftOwner() {
    //$$     return false;
    //$$ }
    //#endif

    /** The entity half of a hit: damage, knockback, effects, the arrow left in the body. World units. */
    @Redirect(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/Projectile;onHitEntity(Lnet/minecraft/world/phys/EntityHitResult;)V"))
    private void gb$p3cHitEntityInWorld(Projectile self, EntityHitResult hit) {
        ScaleFrame.State s = ScaleFrame.activeFrame(self);
        if (s == null || s.frameLevel() == null) {
            onHitEntity(hit);
            return;
        }
        EntityHitResult world = new EntityHitResult(hit.getEntity(), ScaleFrame.toWorld(s.frameLevel(), hit.getLocation()));
        ScaleFrame.outside(self, () -> onHitEntity(world));
    }

    /**
     * Projectiles whose landing is about the entities around them or about
     * their owner (an ender pearl's teleport, a potion's splash, dragon
     * breath) land in the world as a whole.
     */
    //#if MC >= 1.20.5
    @Redirect(method = "hitTargetOrDeflectSelf", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/Projectile;onHit(Lnet/minecraft/world/phys/HitResult;)V"))
    private void gb$p3cLandInWorld(Projectile self, HitResult hit) {
        ScaleFrame.State s = ScaleFrame.activeFrame(self);
        LatticeLevel l = s == null ? null : s.frameLevel();
        if (l == null || !(self instanceof ThrownEnderpearl || self instanceof AbstractThrownPotion || self instanceof DragonFireball)) {
            onHit(hit);
            return;
        }
        Vec3 at = ScaleFrame.toWorld(l, hit.getLocation());
        HitResult world;
        if (hit instanceof EntityHitResult e) world = new EntityHitResult(e.getEntity(), at);
        else if (hit instanceof BlockHitResult b)
            world = new BlockHitResult(at, b.getDirection(), BlockPos.containing(ScaleFrame.toWorld(l, Vec3.atCenterOf(b.getBlockPos()))), b.isInside());
        else world = hit;
        ScaleFrame.outside(self, () -> onHit(world));
    }
    //#else
    //$$ // (MixinThrowableLandClassic, MixinHurtingLandClassic)
    //#endif

    /** Whether the projectile has left its owner compares its box with the owner's: both in world units. */
    //#if MC >= 1.21.2
    @Inject(method = "isOutsideOwnerCollisionRange", at = @At("HEAD"), cancellable = true)
    private void gb$p3cLeftOwnerInWorld(CallbackInfoReturnable<Boolean> cir) {
        Projectile self = (Projectile) (Object) this;
        if (ScaleFrame.activeFrame(self) == null) return;
        boolean[] out = new boolean[1];
        ScaleFrame.outside(self, () -> out[0] = isOutsideOwnerCollisionRange());
    //#else
    //$$ @Inject(method = "checkLeftOwner", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$p3cLeftOwnerInWorld(CallbackInfoReturnable<Boolean> cir) {
    //$$     Projectile self = (Projectile) (Object) this;
    //$$     if (ScaleFrame.activeFrame(self) == null) return;
    //$$     boolean[] out = new boolean[1];
    //$$     ScaleFrame.outside(self, () -> out[0] = checkLeftOwner());
    //#endif
        cir.setReturnValue(out[0]);
    }
}
