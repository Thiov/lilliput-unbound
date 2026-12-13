package gulliverblocks.mixin;

import gulliverblocks.hands.LatticeScreens;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The server remembers which lattice command, structure, jigsaw or test block a player opened (D395): their
 * screens open on the client alone and send back a bare position.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockStateUseR8 {
    //#if MC >= 1.20.5
    @Inject(method = "useWithoutItem", at = @At("RETURN"))
    private void gb$r8GameMasterBlockUsed(Level level, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
    //#else
    //$$ @Inject(method = "use", at = @At("RETURN"))
    //$$ private void gb$r8GameMasterBlockUsed(Level level, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
    //#endif
        LatticeScreens.used(level, player, hit.getBlockPos(), cir.getReturnValue());
    }
}
