//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.hands.Hands;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla's shared range check of block-entity containers (ender chests, crafters, lecterns, chiseled
 * bookshelves, shelves, single-item containers, and modded containers that call it) answers in frame units
 * for blocks of lattice levels (DESIGN.md 9.5, D320): it measured the lattice position against the world
 * player, so their menus closed the tick they opened.
 */
@Mixin(Container.class)
public interface MixinContainerStillValidR6 {
    @Inject(method = "stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z",
            at = @At("HEAD"), cancellable = true)
    private static void gb$r6LatticeRange(BlockEntity be, Player player, float buffer, CallbackInfoReturnable<Boolean> cir) {
        Level level = be.getLevel();
        if (level == null) return;
        Boolean in = Hands.menuInRange(player, level, be.getBlockPos(), buffer);
        if (in != null) cir.setReturnValue(in && level.getBlockEntity(be.getBlockPos()) == be);
    }
}
//#endif
