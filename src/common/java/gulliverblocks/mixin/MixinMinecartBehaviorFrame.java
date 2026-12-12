//#if MC >= 1.21.2
package gulliverblocks.mixin;

import gulliverblocks.frame.Riding;
import gulliverblocks.frame.ScaleFrame;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A framed minecart moves along its rails in frame units; picking up and pushing the bodies around it is
 * entity-to-entity work and runs in world units outside the frame (DESIGN.md 7.3; D112). Which bodies it touches and
 * whether it is fast enough to pick one up are measured in the frame, as a boat's are (round 12, D441: run wholly
 * outside, a 1/8 cart needed eight times its top speed to pick anything up and touched bodies 0.2 world blocks off).
 * A body too big for the cart by size (D438) isn't taken aboard but pushed, as a player or a golem is.
 */
@Mixin({OldMinecartBehavior.class, NewMinecartBehavior.class})
public abstract class MixinMinecartBehaviorFrame extends MinecartBehavior {
    protected MixinMinecartBehaviorFrame(AbstractMinecart minecart) {
        super(minecart);
    }

    @Redirect(method = {"pushAndPickupEntities", "pickupEntities"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;startRiding(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean gb$r12bBoardOutside(Entity rider, Entity cart) {
        if (!Riding.fits(rider, cart)) {
            Riding.refused++;
            gb$r12bPushOutside(rider, cart);
            return false;
        }
        if (ScaleFrame.activeFrame(cart) == null) return rider.startRiding(cart);
        boolean[] ok = new boolean[1];
        ScaleFrame.outside(cart, () -> ok[0] = rider.startRiding(cart));
        return ok[0];
    }

    @Redirect(method = {"pushAndPickupEntities", "pushEntities"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;push(Lnet/minecraft/world/entity/Entity;)V"))
    private void gb$r12bPushOutside(Entity other, Entity cart) {
        if (ScaleFrame.activeFrame(cart) == null) other.push(cart);
        else ScaleFrame.outside(cart, () -> other.push(cart));
    }
}
//#endif
