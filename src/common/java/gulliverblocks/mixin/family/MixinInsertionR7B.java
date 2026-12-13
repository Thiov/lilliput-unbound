//#if MC >= 1.20.5
package gulliverblocks.mixin.family;

import gulliverblocks.family.Insertion;
import gulliverblocks.item.Boundary;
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
 * A block that takes the held item's matter takes only items of its own lattice (D365): any other item is refused and
 * the block is used as with an empty hand (like D314). On vanilla's path (blocks of the world) and on the lattice path
 * ({@code Hands.use}) alike.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinInsertionR7B {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$r7bInsertion(ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit,
                                 CallbackInfoReturnable<InteractionResult> cir) {
        if (Insertion.refuses((BlockBehaviour.BlockStateBase) (Object) this, stack, Boundary.latticeOf(level), player))
            cir.setReturnValue(InteractionResult.TRY_WITH_EMPTY_HAND);
    //#else
    //$$ private void gb$r7bInsertion(ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit,
    //$$                              CallbackInfoReturnable<net.minecraft.world.ItemInteractionResult> cir) {
    //$$     if (Insertion.refuses((BlockBehaviour.BlockStateBase) (Object) this, stack, Boundary.latticeOf(level), player))
    //$$         cir.setReturnValue(net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION);
    //#endif
    }
}
//#endif
