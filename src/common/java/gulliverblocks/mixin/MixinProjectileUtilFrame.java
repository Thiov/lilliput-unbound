package gulliverblocks.mixin;

import gulliverblocks.frame.EntityWindow;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Hit tests of a framed body (a projectile's path, DESIGN.md 8.4; D140)
 * clip the path, which is in frame coordinates, against the boxes of the
 * entities the Entity Window found, which are the world's: the boxes are
 * mapped into the frame, so the hit point comes back in frame coordinates.
 */
@Mixin(ProjectileUtil.class)
public abstract class MixinProjectileUtilFrame {
    @Redirect(method = {"getEntityHitResult", "getManyEntityHitResult"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB gb$p3cBoxInFrame(Entity entity) {
        return EntityWindow.frameBox(entity);
    }
}
