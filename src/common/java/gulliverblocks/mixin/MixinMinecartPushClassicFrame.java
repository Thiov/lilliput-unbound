//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.EntitySelector;
//$$ import net.minecraft.world.entity.animal.IronGolem;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.entity.vehicle.AbstractMinecart;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.phys.AABB;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ import java.util.List;
//$$ import java.util.function.Predicate;
//$$
//$$ /**
//$$  * A framed minecart moves along its rails in frame units; picking up and pushing the bodies around it is
//$$  * entity-to-entity work and runs in world units outside the frame (DESIGN.md 7.3; D112). Before 1.21.2 that work
//$$  * is inline in the cart's tick: framed, its entity queries find nothing and the cart's push runs once outside the
//$$  * frame instead, as vanilla's own lines (MixinMinecartBehaviorFrame's pushAndPickupEntities on the newer versions).
//$$  */
//$$ @Mixin(AbstractMinecart.class)
//$$ public abstract class MixinMinecartPushClassicFrame {
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
//$$     private List<Entity> gb$p3bPickupOutside(Level level, Entity self, AABB box, Predicate<? super Entity> filter) {
//$$         if (ScaleFrame.activeFrame(self) == null) return level.getEntities(self, box, filter);
//$$         ScaleFrame.outside(self, () -> gb$p3bPush((AbstractMinecart) self));
//$$         return List.of();
//$$     }
//$$
//$$     @Redirect(method = "tick", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
//$$     private List<Entity> gb$p3bPushOutside(Level level, Entity self, AABB box) {
//$$         if (ScaleFrame.activeFrame(self) == null) return level.getEntities(self, box);
//$$         ScaleFrame.outside(self, () -> gb$p3bPush((AbstractMinecart) self));
//$$         return List.of();
//$$     }
//$$
//$$     /** Vanilla 1.21.1's push and pick-up of the cart's tick, in world units. */
//$$     private static void gb$p3bPush(AbstractMinecart cart) {
//$$         AABB box = cart.getBoundingBox().inflate(0.2F, 0.0D, 0.2F);
//$$         if (cart.getMinecartType() == AbstractMinecart.Type.RIDEABLE && cart.getDeltaMovement().horizontalDistanceSqr() > 0.01D) {
//$$             for (Entity e : cart.level().getEntities(cart, box, EntitySelector.pushableBy(cart))) {
//$$                 if (!(e instanceof Player) && !(e instanceof IronGolem) && !(e instanceof AbstractMinecart) && !cart.isVehicle() && !e.isPassenger()) {
//$$                     e.startRiding(cart);
//$$                 } else {
//$$                     e.push(cart);
//$$                 }
//$$             }
//$$         } else {
//$$             for (Entity e : cart.level().getEntities(cart, box)) {
//$$                 if (!cart.hasPassenger(e) && e.isPushable() && e instanceof AbstractMinecart) e.push(cart);
//$$             }
//$$         }
//$$     }
//$$ }
//#endif
