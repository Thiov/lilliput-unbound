package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * A body standing on a scaled boat stays on it when the boat's top creeps up by a hair (round 12, D440; see
 * {@link Riding#standOnBoats}): the entity boxes a body's move collides with, the boat's top at the body's feet.
 */
@Mixin(Entity.class)
public abstract class MixinEntityStandR12B {
    @ModifyVariable(method = "collide", at = @At("STORE"), ordinal = 0)
    private List<VoxelShape> gb$r12bStandOnBoats(List<VoxelShape> shapes) {
        List<VoxelShape> stood = Riding.standOnBoats((Entity) (Object) this, shapes);
        gb$r13cRise = Riding.rise((Entity) (Object) this, shapes, stood);
        return stood;
    }

    /** What the boat under this body rose by since its last move (D469). */
    @Unique
    private double gb$r13cRise;

    /** A body coming down on the boat it stands on ends on its top, so it rises with a bobbing boat instead of sinking into it. */
    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void gb$r13cCarriedUp(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        double rise = gb$r13cRise;
        if (!(rise > 0.0D)) return;
        gb$r13cRise = 0.0D;
        Vec3 to = cir.getReturnValue();
        if (movement.y < 0.0D && Math.abs(to.y) < 1.0E-7D) cir.setReturnValue(new Vec3(to.x, rise, to.z));
    }
}
