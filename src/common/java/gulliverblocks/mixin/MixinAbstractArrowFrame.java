//#if MC >= 1.21.11
package gulliverblocks.mixin;

import gulliverblocks.frame.EntityWindow;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * A framed arrow that crosses several entities in one tick hits the nearest
 * first: vanilla sorts by the distance from the arrow to each entity's
 * position, which for a framed arrow would compare a frame point with world
 * points (P3 rest, D140). Before 1.21.11 an arrow takes the one nearest
 * hit per step (findHitEntity) and sorts nothing.
 */
@Mixin(AbstractArrow.class)
public abstract class MixinAbstractArrowFrame {
    @Redirect(method = "stepMoveAndHit", at = @At(value = "INVOKE", target = "Ljava/util/ArrayList;sort(Ljava/util/Comparator;)V"))
    private void gb$p3cSortInFrame(ArrayList<EntityHitResult> hits, Comparator<EntityHitResult> byDistance) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (ScaleFrame.activeFrame(self) == null) {
            hits.sort(byDistance);
            return;
        }
        Vec3 from = self.position();
        hits.sort(Comparator.comparingDouble(h -> from.distanceToSqr(EntityWindow.framePosition(h.getEntity()))));
    }
}
//#endif
