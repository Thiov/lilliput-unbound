package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.AreaEffectCloud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A cloud left by a scaled lingering potion (round 6, D346): vanilla's minimum radius 0.5 and height 0.5 in its
 * units, so a 1/8 cloud of radius 3/8 lives its full time instead of vanishing on its first tick.
 */
@Mixin(AreaEffectCloud.class)
public abstract class MixinAreaEffectCloudScaleR6P {
    @ModifyConstant(method = {"serverTick", "getDimensions"}, constant = @Constant(floatValue = 0.5F))
    private float gb$r6pCloudMinimum(float c) {
        int k = ProjectileScale.cloudLattice((AreaEffectCloud) (Object) this);
        return k == 0 ? c : c * (float) ProjectileScale.size(k);
    }
}
