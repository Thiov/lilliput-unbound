//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.RedStoneWireBlock;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * Dust powered across scales (D333) before 1.21.2, which has no wire evaluators: the wire's own target strength
//$$  * takes the signal arriving through the markers it touches, as MixinWireEvaluatorR6R gives the newer evaluator's
//$$  * incoming wire signal.
//$$  */
//$$ @Mixin(RedStoneWireBlock.class)
//$$ public abstract class MixinWireStrengthClassicR6R {
//$$     @Inject(method = "calculateTargetStrength", at = @At("RETURN"), cancellable = true)
//$$     private void gb$r6rAcross(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
//$$         int across = gulliverblocks.seam.SeamRedstone.wireAcross(level, pos) - 1;
//$$         if (across > cir.getReturnValueI()) cir.setReturnValue(across);
//$$     }
//$$ }
//#endif
