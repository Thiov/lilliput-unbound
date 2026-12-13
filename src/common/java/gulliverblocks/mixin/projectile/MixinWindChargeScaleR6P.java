//#if MC >= 1.20.5
package gulliverblocks.mixin.projectile;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.BreezeWindCharge;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A wind charge's burst at its scale (round 6, D346): radius 1.2 (a breeze's 3) times 2^k. A burst on a block runs
 * in the charge's frame, where an explosion becomes a world explosion of power x 2^k already (D142); a burst on a
 * body runs in the world (D140) and is scaled here.
 */
@Mixin({WindCharge.class, BreezeWindCharge.class})
public abstract class MixinWindChargeScaleR6P {
    @ModifyConstant(method = "explode", constant = {@Constant(floatValue = 1.2F), @Constant(floatValue = 3.0F)}, require = 1)
    private float gb$r6pBurst(float radius) {
        Entity self = (Entity) (Object) this;
        int k = ProjectileScale.lattice(self);
        return k == 0 || self.level() instanceof LatticeLevel ? radius : radius * (float) ProjectileScale.size(k);
    }
}
//#endif
