package gulliverblocks.mixin;

import gulliverblocks.hands.Hands;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Menus of blocks in lattice levels (crafting tables, anvils, ...) check distance in frame units (DESIGN.md 9.5). */
@Mixin(AbstractContainerMenu.class)
public abstract class MixinMenuLatticeRange {
    @Inject(method = "stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void gb$latticeRange(ContainerLevelAccess access, Player player, Block block, CallbackInfoReturnable<Boolean> cir) {
        Boolean lattice = access.evaluate((level, pos) -> {
            Boolean in = Hands.menuInRange(player, level, pos, 4.0D);
            return in == null ? null : in && level.getBlockState(pos).is(block);
        }, null);
        if (lattice != null) cir.setReturnValue(lattice);
    }
}
