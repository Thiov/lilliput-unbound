package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A falling anvil (or dripstone) hurts by the distance it fell in the
 * world (P3 rest, D144): the fall is measured in its frame, where it also
 * finds the bodies under it through the Entity Window, but damage is a body
 * rule (DESIGN.md 7.4) like a living body's own fall (D47). A 1/8 anvil
 * that fell 8 of its own blocks fell one world block.
 */
@Mixin(FallingBlockEntity.class)
public abstract class MixinFallingBlockFrame {
    //#if MC >= 1.21.2
    @ModifyVariable(method = "causeFallDamage", at = @At("HEAD"), argsOnly = true)
    private double gb$p3cWorldFallDistance(double fallDistance) {
        ScaleFrame.State s = ScaleFrame.activeFrame((FallingBlockEntity) (Object) this);
        return s == null ? fallDistance : Math.scalb(fallDistance, s.lattice());
    }
    //#else
    //$$ @ModifyVariable(method = "causeFallDamage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    //$$ private float gb$p3cWorldFallDistance(float fallDistance) {
    //$$     ScaleFrame.State s = ScaleFrame.activeFrame((FallingBlockEntity) (Object) this);
    //$$     return s == null ? fallDistance : Math.scalb(fallDistance, s.lattice());
    //$$ }
    //#endif
}
