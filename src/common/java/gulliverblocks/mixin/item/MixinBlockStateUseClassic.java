//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.version.classic.BlockUse;
//$$ import net.minecraft.world.InteractionHand;
//$$ import net.minecraft.world.InteractionResult;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.state.BlockBehaviour;
//$$ import net.minecraft.world.phys.BlockHitResult;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * {@code MixinInsertionR7B} and {@code MixinBlockStateTooBigR6} before 1.20.5 (D472): a block use with an item the block's
//$$  * lattice refuses, or one too big for the body, is the use with an empty hand.
//$$  */
//$$ @Mixin(BlockBehaviour.BlockStateBase.class)
//$$ public abstract class MixinBlockStateUseClassic {
//$$     @Inject(method = "use", at = @At("HEAD"), cancellable = true)
//$$     private void gb$r7bUse(Level level, Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
//$$         BlockBehaviour.BlockStateBase self = (BlockBehaviour.BlockStateBase) (Object) this;
//$$         InteractionResult r = BlockUse.instead(self, level, player, hand, () -> self.use(level, player, hand, hit));
//$$         if (r != null) cir.setReturnValue(r);
//$$     }
//$$ }
//#endif
