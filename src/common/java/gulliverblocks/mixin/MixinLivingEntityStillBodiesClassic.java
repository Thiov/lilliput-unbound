//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.debug.SelfTest;
//$$ import gulliverblocks.family.Contact;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.Mob;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * Self-test runs only, before 1.21.2 (D457): a NoAI mob on the server gets the effects of the blocks it stands on and
//$$  * in every tick, without moving, as 1.21.2+ applies them to every server-side body after its travel (a NoAI mob
//$$  * doesn't travel on either). The self-test's still bodies are NoAI mobs that must touch blocks (contacts, plates,
//$$  * cauldrons); 1.21.1 applies block effects only inside a move. Ordinary play keeps 1.21.1's NoAI mobs.
//$$  */
//$$ @Mixin(LivingEntity.class)
//$$ public abstract class MixinLivingEntityStillBodiesClassic {
//$$     @Inject(method = "aiStep", at = @At("TAIL"))
//$$     private void gb$stillBodyBlockEffects(CallbackInfo ci) {
//$$         LivingEntity self = (LivingEntity) (Object) this;
//$$         if (!SelfTest.ENABLED || !(self instanceof Mob m) || !m.isNoAi() || self.level().isClientSide() || self.isRemoved()) return;
//$$         if (self.onGround()) {
//$$             BlockPos pos = self.getOnPosLegacy();
//$$             BlockState state = self.level().getBlockState(pos);
//$$             state.getBlock().stepOn(self.level(), pos, state, self);
//$$             Contact.stepOn(self);
//$$             Contact.slimeStep(self);
//$$         }
//$$         ((EntityInsideInvokerClassic) self).gb$tryCheckInsideBlocks();
//$$     }
//$$ }
//#endif
