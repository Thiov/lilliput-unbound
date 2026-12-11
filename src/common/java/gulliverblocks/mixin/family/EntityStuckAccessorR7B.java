package gulliverblocks.mixin.family;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Self-test: whether a block holds a body (its stuck speed multiplier, D368). */
@Mixin(Entity.class)
public interface EntityStuckAccessorR7B {
    @Accessor("stuckSpeedMultiplier")
    Vec3 gb$r7bStuck();
}
