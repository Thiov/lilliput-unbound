package gulliverblocks.mixin;

import gulliverblocks.frame.Matter;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A small scaled thing's moves reach its watchers at its own precision (round 12, D440): the tracker sends a position
 * once the thing moved vanilla's 0.0028 blocks, smaller moves only with the next 60-tick resync. For a 1/8 boat that is
 * 0.022 of its blocks: its last settling on 1/8 water reached the client seconds late, in one step, and a 1/8 body
 * standing on it hopped. The threshold is vanilla's in the thing's own blocks for things of a finer lattice (what a
 * normal thing's watchers get, at its size); never coarser than vanilla's.
 */
@Mixin(ServerEntity.class)
public abstract class MixinServerEntityPrecisionR12B {
    @Shadow
    @Final
    private Entity entity;

    @ModifyConstant(method = {"sendChanges", "handleMinecartPosRot"}, constant = @Constant(doubleValue = 7.62939453125E-6D))
    private double gb$r12bMoveThreshold(double threshold) {
        int k = Matter.lattice(entity);
        return k < 0 ? Math.scalb(threshold, 2 * k) : threshold;
    }
}
