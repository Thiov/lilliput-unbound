package gulliverblocks.mixin;

import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.matter.ItemUse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scaled items on vanilla's own use path (round 3, D151, D152): a scaled
 * item used on a block of the world acts in its lattice (a 1/8 block is
 * placed at 1/8, a 1/8 flint and steel lights a 1/8 fire), and scaled
 * buckets and lily pads aim in their own lattice.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class MixinServerPlayerGameModeItems {
    @Redirect(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$r3mUseOn(ItemStack stack, UseOnContext context) {
        if (ItemScale.of(stack) != 0 && context.getPlayer() instanceof ServerPlayer p && !(p.level() instanceof LatticeLevel)) {
            return ItemUse.onWorldBlock(p, context.getHand(),
                    new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside()));
        }
        return stack.useOn(context);
    }

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void gb$r3mUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult r = ItemUse.use(player, stack, hand);
        if (r != null) cir.setReturnValue(r);
    }
}
