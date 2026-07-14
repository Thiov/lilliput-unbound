package gulliverblocks.mixin;

import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Block-identity menus (crafting table, stonecutter, grindstone, loom,
 * anvil, enchanting table, smithing table...) validate with "is the
 * block at my position still X?". When X actually lives INSIDE a
 * scaled host at that position, accept it — this keeps a 2x crafting
 * table's (or a 1/8 stonecutter's) screen open.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class MixinAbstractContainerMenuStillValid {

    @Inject(method = "stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",
            at = @At("RETURN"), cancellable = true)
    private static void gulliverblocks$hostedBlockStillValid(ContainerLevelAccess access, Player player,
                                                             Block block,
                                                             CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;
        boolean hosted = access.evaluate((level, pos) -> {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MicroHostBlockEntity host && host.containsBlock(block)) {
                return player.isWithinBlockInteractionRange(pos, 4.0);
            }
            if (be instanceof BigBlockEntity big && big.getContained().is(block)) {
                // pos is the master (min-corner) cell; the player may be
                // touching a face up to `edge` cells away, so widen the range.
                BigBlockEntity master = big.master();
                int edge = master != null ? master.edgeCells() : big.edgeCells();
                return player.isWithinBlockInteractionRange(pos, 4.0 + edge);
            }
            return false;
        }, false);
        if (hosted) cir.setReturnValue(true);
    }
}
