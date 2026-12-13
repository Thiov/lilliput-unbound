//#if MC >= 1.20.5
package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A held item too big to hold (D310) is used on no block (D311): a bucket doesn't fill from a cauldron, a
 * disc doesn't go into a jukebox. The block is used as with an empty hand instead (doors, levers, chests
 * still open), on vanilla's path and on the lattice path ({@code Hands.use}) alike.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockStateTooBigR6 {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$r6iUseItemOn(ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit,
                                 CallbackInfoReturnable<InteractionResult> cir) {
        if (player != null && !gulliverblocks.family.Insertion.stripped(stack) && !ItemLaws.canHold(player, stack)) cir.setReturnValue(InteractionResult.TRY_WITH_EMPTY_HAND);
    //#else
    //$$ private void gb$r6iUseItemOn(ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit,
    //$$                              CallbackInfoReturnable<net.minecraft.world.ItemInteractionResult> cir) {
    //$$     if (player != null && !gulliverblocks.family.Insertion.stripped(stack) && !ItemLaws.canHold(player, stack))
    //$$         cir.setReturnValue(net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION);
    //#endif
    }
}
//#endif
