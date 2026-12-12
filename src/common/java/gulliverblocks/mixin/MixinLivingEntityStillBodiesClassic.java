//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.debug.SelfTest;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.Mob;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Self-test runs only, before 1.21.2 (D457): a NoAI mob on the server moves by its physics (gravity, collisions,
//$$  * the blocks it touches) as on 1.21.2+, where any server-side body simulates its movement. The self-test's still
//$$  * bodies are NoAI mobs that must fall, land and touch blocks; ordinary play keeps 1.21.1's frozen NoAI mobs.
//$$  */
//$$ @Mixin(LivingEntity.class)
//$$ public abstract class MixinLivingEntityStillBodiesClassic {
//$$     private static boolean still(LivingEntity self) {
//$$         return SelfTest.ENABLED && self instanceof Mob m && m.isNoAi() && !self.level().isClientSide() && self.getControllingPassenger() == null;
//$$     }
//$$
//$$     @Redirect(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isControlledByLocalInstance()Z"))
//$$     private boolean gb$stillBodyTravels(LivingEntity self) {
//$$         return self.isControlledByLocalInstance() || still(self);
//$$     }
//$$
//$$     /** 1.21.2+ damps only bodies that don't simulate their movement. */
//$$     @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isEffectiveAi()Z", ordinal = 0))
//$$     private boolean gb$stillBodyUndamped(LivingEntity self) {
//$$         return self.isEffectiveAi() || still(self);
//$$     }
//$$ }
//#endif
