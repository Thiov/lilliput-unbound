//#if MC >= 1.21.2
package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A framed minecart moves along its rails in frame units; picking up and
 * pushing the bodies around it is entity-to-entity work and runs in world
 * units outside the frame (DESIGN.md 7.3; D112).
 */
@Mixin({OldMinecartBehavior.class, NewMinecartBehavior.class})
public abstract class MixinMinecartBehaviorFrame extends MinecartBehavior {
    protected MixinMinecartBehaviorFrame(AbstractMinecart minecart) {
        super(minecart);
    }

    @Inject(method = "pushAndPickupEntities", at = @At("HEAD"), cancellable = true)
    private void gb$p3bPushOutside(CallbackInfoReturnable<Boolean> cir) {
        if (ScaleFrame.activeFrame(this.minecart) == null) return;
        boolean[] result = new boolean[1];
        ScaleFrame.outside(this.minecart, () -> result[0] = pushAndPickupEntities());
        cir.setReturnValue(result[0]);
    }
}
//#endif
