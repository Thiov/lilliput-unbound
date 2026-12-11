package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.StuckArrows;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While an arrow's hit is handled, an arrow that sticks in the body is of the arrow's lattice (play-test 7, D406). */
@Mixin(AbstractArrow.class)
public abstract class MixinAbstractArrowStuckR9 {
    @Inject(method = "onHitEntity", at = @At("HEAD"))
    private void gb$r9StuckHit(EntityHitResult hit, CallbackInfo ci) {
        StuckArrows.hitting((AbstractArrow) (Object) this);
    }

    @Inject(method = "onHitEntity", at = @At("RETURN"))
    private void gb$r9StuckHitDone(EntityHitResult hit, CallbackInfo ci) {
        StuckArrows.hitDone();
    }
}
