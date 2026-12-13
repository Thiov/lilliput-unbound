package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeHandsClient;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The client's attack and use on lattice blocks go to the server as
 * lattice actions instead of vanilla's packets (DESIGN.md 9, 15), and the
 * client predicts 12.2 for blocks of the world like the server applies it.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MixinMultiPlayerGameModeHands {
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void gb$p4bStartDestroy(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        Boolean r = LatticeHandsClient.attack(pos, true);
        if (r != null) cir.setReturnValue(r);
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void gb$p4bContinueDestroy(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        Boolean r = LatticeHandsClient.attack(pos, false);
        if (r != null) cir.setReturnValue(r);
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"))
    private void gb$p4bStopDestroy(CallbackInfo ci) {
        LatticeHandsClient.release();
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void gb$p4bUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult blockHit, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult r = LatticeHandsClient.use(player, hand, blockHit);
        if (r != null) cir.setReturnValue(r);
    }

    /** Pick block on a lattice hit: the hit's position is a lattice position, not a world block (pick with scale: open, 14.5). */
    //#if MC >= 1.21.2
    @Inject(method = "handlePickItemFromBlock", at = @At("HEAD"), cancellable = true)
    private void gb$p4bPickItem(BlockPos pos, boolean includeData, CallbackInfo ci) {
        if (Minecraft.getInstance().hitResult instanceof LatticeBlockHitResult) ci.cancel();
    }
    //#else
    //$$ // (before 1.21.4 pick block is the client's own: MixinMinecraftTargeting)
    //#endif

    /**
     * A scaled item used on a block of the world isn't predicted with vanilla's normal-size result (D282): the
     * server uses it in its own lattice (MixinServerPlayerGameModeItems). Vanilla's prediction placed a normal
     * block for a moment, or refused one that would overlap a tiny player and showed nothing at all; the arm
     * swings instead; the server plays the place sound to the placer when it placed the block (D397).
     */
    @Redirect(method = "performUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$r5ScaledUseOn(ItemStack stack, net.minecraft.world.item.context.UseOnContext context) {
        // Only block items are placed: anything else (buckets, lily pads aim with their use; tools act on the block) keeps
        // vanilla's client path, so a bucket still goes on to its use and its packet (play-test 4: buckets stopped working).
        // Items that make an entity (carts, armor stands, frames, crystals, eggs) make it in their own lattice (D340): no
        // normal-size prediction either. Boats aim with their use, so their (empty) useOn stays vanilla's.
        net.minecraft.world.item.Item item = stack.getItem();
        boolean places = gulliverblocks.matter.EntityItems.placesEntity(item) && !(item instanceof net.minecraft.world.item.BoatItem);
        if (gulliverblocks.api.ItemScale.of(stack) == 0 || !(context.getPlayer() instanceof LocalPlayer p)
                || !(item instanceof net.minecraft.world.item.BlockItem) && !places || gulliverblocks.matter.ItemUse.aims(item))
            return stack.useOn(context);
        if (!gulliverblocks.item.ItemLaws.mayUse(p, stack, context.getHand())) return InteractionResult.FAIL;
        return InteractionResult.SUCCESS; // the place sound is the server's (D397)
    }

    //#if MC >= 1.21.2
    @Redirect(method = "performUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$p4bOperate(BlockState state, ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!Hands.mayOperate(player, state, 0)) return InteractionResult.PASS;
    //#elif MC < 1.20.5
    //$$ @Redirect(method = "performUseItemOn", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/block/state/BlockState;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    //$$ private InteractionResult gb$p4bOperate(BlockState state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
    //$$     return Hands.mayOperate(player, state, 0) ? state.use(level, player, hand, hit) : InteractionResult.PASS;
    //$$ }
    //#else
    //$$ @Redirect(method = "performUseItemOn", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/ItemInteractionResult;"))
    //$$ private net.minecraft.world.ItemInteractionResult gb$p4bOperate(BlockState state, ItemStack stack, Level level, Player player, InteractionHand hand,
    //$$                                                                  BlockHitResult hit) {
    //$$     if (!Hands.mayOperate(player, state, 0)) return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    //#endif
    //#if MC >= 1.20.5
        return state.useItemOn(stack, level, player, hand, hit);
    }
    //#endif
}
