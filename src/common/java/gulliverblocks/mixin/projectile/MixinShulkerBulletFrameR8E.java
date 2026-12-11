package gulliverblocks.mixin.projectile;

import gulliverblocks.frame.FrameSpace;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A scaled shulker bullet (born at its shulker's body lattice, D345) flies its whole tick in its lattice's Scale Frame
 * (round 8, D391): its block steps, the blocks it avoids and its speed are its lattice's. Its target is a world body
 * (found through the lattice level's lookup of the world's entities); where the bullet steers by it, the target's
 * position, height and block are read in the bullet's frame.
 */
@Mixin(ShulkerBullet.class)
public abstract class MixinShulkerBulletFrameR8E {
    @Unique
    private boolean gb$r8eFramed;

    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$r8eTickEnter(CallbackInfo ci) {
        ShulkerBullet self = (ShulkerBullet) (Object) this;
        gb$r8eFramed = !self.level().isClientSide() && ScaleFrame.enterBody(self);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$r8eTickExit(CallbackInfo ci) {
        if (!gb$r8eFramed) return;
        gb$r8eFramed = false;
        ScaleFrame.exit((ShulkerBullet) (Object) this);
    }

    @Unique
    private ScaleFrame.State gb$r8eFrame(Entity other) {
        ShulkerBullet self = (ShulkerBullet) (Object) this;
        if (other == self) return null;
        ScaleFrame.State s = ScaleFrame.activeFrame(self);
        return s == null || s.space() == null || ScaleFrame.activeFrame(other) != null ? null : s;
    }

    @Redirect(method = "selectNextMoveDirection", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getX()D"))
    private double gb$r8eTargetX(Entity e) {
        ScaleFrame.State s = gb$r8eFrame(e);
        return s == null ? e.getX() : ScaleFrame.toFrameX(s.space(), e.getX());
    }

    @Redirect(method = "selectNextMoveDirection", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getY()D"))
    private double gb$r8eTargetY(Entity e) {
        ScaleFrame.State s = gb$r8eFrame(e);
        return s == null ? e.getY() : ScaleFrame.toFrameY(s.space(), e.getY());
    }

    @Redirect(method = "selectNextMoveDirection", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getZ()D"))
    private double gb$r8eTargetZ(Entity e) {
        ScaleFrame.State s = gb$r8eFrame(e);
        return s == null ? e.getZ() : ScaleFrame.toFrameZ(s.space(), e.getZ());
    }

    @Redirect(method = "selectNextMoveDirection", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBbHeight()F"))
    private float gb$r8eTargetHeight(Entity e) {
        ScaleFrame.State s = gb$r8eFrame(e);
        return s == null ? e.getBbHeight() : Math.scalb(e.getBbHeight(), -s.lattice());
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos gb$r8eTargetBlock(Entity e) {
        ScaleFrame.State s = gb$r8eFrame(e);
        FrameSpace space = s == null ? null : s.space();
        return space == null ? e.blockPosition() : BlockPos.containing(ScaleFrame.toFrame(space, e.position()));
    }
}
