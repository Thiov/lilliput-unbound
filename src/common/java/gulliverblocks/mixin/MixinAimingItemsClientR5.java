package gulliverblocks.mixin;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A scaled bucket or lily pad isn't predicted on the client (D273): vanilla's prediction would place (or
 * take) a normal-size fluid or pad at the world block for a moment (play-test 2: "scaled water appears
 * normal-sized for a split second"), while the server uses the item in its own lattice (matter/ItemUse).
 * The use packet is sent before this runs, so the server still gets it; the arm swings.
 */
@Mixin({BucketItem.class, PlaceOnWaterBlockItem.class})
public abstract class MixinAimingItemsClientR5 {
    //#if MC >= 1.21.2
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void gb$r5NoScaledPrediction(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide() && ItemScale.of(player.getItemInHand(hand)) != 0) cir.setReturnValue(InteractionResult.SUCCESS);
    }
    //#else
    //$$ @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$r5NoScaledPrediction(Level level, Player player, InteractionHand hand,
    //$$                                       CallbackInfoReturnable<net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack>> cir) {
    //$$     net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
    //$$     if (level.isClientSide() && ItemScale.of(stack) != 0) cir.setReturnValue(net.minecraft.world.InteractionResultHolder.success(stack));
    //$$ }
    //#endif
}
