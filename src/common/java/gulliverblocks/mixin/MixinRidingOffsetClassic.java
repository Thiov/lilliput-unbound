//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.api.Bodies;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.vehicle.Boat;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$
//$$ /**
//$$  * A scaled body's own riding offset (how deep it sits, a constant in blocks before 1.20.5) scales with it, as the newer
//$$  * versions' attachment points do with its dimensions (D476). Gulliver scales its own bodies' offset at the same call; its
//$$  * share is left to it.
//$$  */
//$$ @Mixin({Entity.class, Boat.class})
//$$ public abstract class MixinRidingOffsetClassic {
//$$     @ModifyArg(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
//$$             at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity$MoveFunction;accept(Lnet/minecraft/world/entity/Entity;DDD)V"), index = 2)
//$$     private double gb$ridingOffset(Entity passenger, double x, double y, double z) {
//$$         return y + passenger.getMyRidingOffset() * (Bodies.size(passenger) - Bodies.external(passenger));
//$$     }
//$$ }
//#endif
