package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.StuckArrows;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each change of a body's arrow count updates the sizes of its stuck arrows (play-test 7, D406). */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityStuckR9 {
    @Inject(method = "setArrowCount", at = @At("HEAD"))
    private void gb$r9StuckCount(int count, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        StuckArrows.onCount(self, self.getArrowCount(), count);
    }
}
