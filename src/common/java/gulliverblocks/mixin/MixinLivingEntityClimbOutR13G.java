package gulliverblocks.mixin;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A giant climbs out of a giant pool (D543, owner's play-test of 1.0.0): vanilla lifts a body that pushes against the
 * shore when there is room 0.6 of a block higher, with 0.3 of a block a tick. An 8x body has to come 4.8 blocks higher to
 * clear an 8x shore, so it never climbed out. Both numbers count in the body's blocks; the lift by the square root of
 * the size, since a giant falls with the world's gravity. Bodies up to size 1 and framed ones keep vanilla's numbers.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityClimbOutR13G {
    //#if MC >= 1.21.11
    @ModifyConstant(method = "jumpOutOfFluid", constant = @Constant(doubleValue = 0.6000000238418579D))
    //#elif MC >= 1.21.2 && (NEOFORGE || FORGE)
    //$$ @ModifyConstant(method = "travelInFluid(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/material/FluidState;)V", constant = @Constant(doubleValue = 0.6000000238418579D))
    //#elif MC >= 1.21.2
    //$$ @ModifyConstant(method = "travelInFluid(Lnet/minecraft/world/phys/Vec3;)V", constant = @Constant(doubleValue = 0.6000000238418579D))
    //#else
    //$$ @ModifyConstant(method = "travel", constant = @Constant(doubleValue = 0.6000000238418579D))
    //#endif
    private double gb$r13gRoom(double room) {
        return room * gb$r13gGiant();
    }

    //#if MC >= 1.21.11
    @ModifyConstant(method = "jumpOutOfFluid", constant = @Constant(doubleValue = 0.30000001192092896D))
    //#elif MC >= 1.21.2 && (NEOFORGE || FORGE)
    //$$ @ModifyConstant(method = "travelInFluid(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/material/FluidState;)V", constant = @Constant(doubleValue = 0.30000001192092896D))
    //#elif MC >= 1.21.2
    //$$ @ModifyConstant(method = "travelInFluid(Lnet/minecraft/world/phys/Vec3;)V", constant = @Constant(doubleValue = 0.30000001192092896D))
    //#else
    //$$ @ModifyConstant(method = "travel", constant = @Constant(doubleValue = 0.30000001192092896D))
    //#endif
    private double gb$r13gLift(double lift) {
        return lift * Math.sqrt(gb$r13gGiant());
    }

    @Unique
    private double gb$r13gGiant() {
        Entity self = (Entity) (Object) this;
        if (ScaleFrame.activeFrame(self) != null) return 1.0D;
        double size = Bodies.size(self);
        return size > 1.0D && Double.isFinite(size) ? size : 1.0D;
    }
}
