//#if MC >= 1.20.5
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
    //#if MC >= 1.21.11
    @Shadow
    protected abstract AABB getAttackBoundingBox(double horizontalExpansion);

    @Redirect(method = "isWithinMeleeAttackRange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getAttackBoundingBox(D)Lnet/minecraft/world/phys/AABB;"))
    private AABB gb$r9Reach(Mob self, double expansion) {
        double size = Bodies.size(self);
        return this.getAttackBoundingBox(size == 1.0D ? expansion : expansion * size);
    }
    //#else
    //$$ /** Vanilla's fixed reach before 1.21.11 (weapons have no attack range yet): sqrt(2.04) - 0.6 blocks. */
    //$$ private static final double GB_REACH = Math.sqrt(2.04F) - 0.6F;
    //$$
    //$$ /** 1.21.10: the box is inflated by the fixed reach inside; the difference to the reach times the size is added (D404). */
    //$$ @Redirect(method = "isWithinMeleeAttackRange", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/Mob;getAttackBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    //$$ private AABB gb$r9Reach(Mob self) {
    //$$     AABB box = ((MobAttackBoxInvokerR9) self).gb$r9AttackBox();
    //$$     double size = Bodies.size(self);
    //$$     if (size == 1.0D) return box;
    //$$     double d = GB_REACH * (size - 1.0D);
    //$$     return box.inflate(d, 0.0D, d);
    //$$ }
    //#endif
}
//#endif
