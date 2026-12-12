//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.Riding;
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.vehicle.AbstractMinecart;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Before 1.21.2 a minecart pushes and picks up the bodies around it in its own tick (no MinecartBehavior): which
//$$  * bodies it touches and whether it is fast enough to pick one up are measured in its frame, the boarding and the
//$$  * pushes run in world units outside the frame (D112, round 12 D441), and a body too big for the cart by size (D438)
//$$  * is pushed instead of taken aboard, as MixinMinecartBehaviorFrame does on the newer versions.
//$$  */
//$$ @Mixin(AbstractMinecart.class)
//$$ public abstract class MixinMinecartPushClassicFrame {
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;startRiding(Lnet/minecraft/world/entity/Entity;)Z"))
//$$     private boolean gb$r12bBoardOutside(Entity rider, Entity cart) {
//$$         if (!Riding.fits(rider, cart)) {
//$$             Riding.refused++;
//$$             gb$r12bPushOutside(rider, cart);
//$$             return false;
//$$         }
//$$         if (ScaleFrame.activeFrame(cart) == null) return rider.startRiding(cart);
//$$         boolean[] ok = new boolean[1];
//$$         ScaleFrame.outside(cart, () -> ok[0] = rider.startRiding(cart));
//$$         return ok[0];
//$$     }
//$$
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(Lnet/minecraft/world/entity/Entity;)V"))
//$$     private void gb$r12bPushOutside(Entity other, Entity cart) {
//$$         if (ScaleFrame.activeFrame(cart) == null) other.push(cart);
//$$         else ScaleFrame.outside(cart, () -> other.push(cart));
//$$     }
//$$ }
//#endif
