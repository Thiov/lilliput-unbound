package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/**
 * A body standing on a scaled boat stays on it when the boat's top creeps up by a hair (round 12, D440; see
 * {@link Riding#standOnBoats}): the entity boxes a body's move collides with, the boat's top at the body's feet.
 */
@Mixin(Entity.class)
public abstract class MixinEntityStandR12B {
    @ModifyVariable(method = "collide", at = @At("STORE"), ordinal = 0)
    private List<VoxelShape> gb$r12bStandOnBoats(List<VoxelShape> shapes) {
        return Riding.standOnBoats((Entity) (Object) this, shapes);
    }
}
