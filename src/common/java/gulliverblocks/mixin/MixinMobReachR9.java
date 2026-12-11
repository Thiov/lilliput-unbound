package gulliverblocks.mixin;

import gulliverblocks.api.Bodies;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A mob's melee reach is measured in its own size (play-test 7, D404). Vanilla
 * widens the mob's box by a fixed 0.83 blocks (or its weapon's attack range,
 * also in blocks), so a 1/8 zombie hit from eleven times its width and an 8x
 * one only a sliver past its box; both reaches are scaled by the body's size.
 */
@Mixin(Mob.class)
public abstract class MixinMobReachR9 {
    @Shadow
    protected abstract AABB getAttackBoundingBox(double horizontalExpansion);

    @Redirect(method = "isWithinMeleeAttackRange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getAttackBoundingBox(D)Lnet/minecraft/world/phys/AABB;"))
    private AABB gb$r9Reach(Mob self, double expansion) {
        double size = Bodies.size(self);
        return this.getAttackBoundingBox(size == 1.0D ? expansion : expansion * size);
    }
}
