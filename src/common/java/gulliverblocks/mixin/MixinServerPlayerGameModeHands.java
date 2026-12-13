package gulliverblocks.mixin;

import gulliverblocks.hands.Hands;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 12.2 for blocks of the world on vanilla's own path: a body uses a normal
 * block only inside the use window, pushes normal doors, trapdoors and
 * fence gates open only when they are at most twice its scale, and sleeps
 * only in beds of its own lattice. A refused block passes, so the held
 * item is still used (a block is still placed against the door).
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class MixinServerPlayerGameModeHands {
    //#if MC >= 1.21.2
    @Redirect(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;useItemOn(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$p4bOperate(BlockState state, ItemStack stack, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!Hands.mayOperate(player, state, 0)) return InteractionResult.PASS;
    //#elif MC < 1.20.5
    //$$ @Redirect(method = "useItemOn", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/block/state/BlockState;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    //$$ private InteractionResult gb$p4bOperate(BlockState state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
    //$$     return Hands.mayOperate(player, state, 0) ? state.use(level, player, hand, hit) : InteractionResult.PASS;
    //$$ }
    //#else
    //$$ @Redirect(method = "useItemOn", at = @At(value = "INVOKE",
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
