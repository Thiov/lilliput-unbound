package gulliverblocks.mixin.item;

import gulliverblocks.item.Carrying;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A player can't take an item more than 8 times its size out of any menu (D316): every
 * {@code Slot.mayPickup} of the one click handler (pick up, quick move, swap with the hotbar, gather by
 * double click), so chests, crafting, smithing, stonecutter, villager and modded result slots alike.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class MixinContainerMenuCarryR6 {
    @Redirect(method = "doClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;mayPickup(Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean gb$r6iMayTake(Slot slot, Player player) {
        return slot.mayPickup(player) && Carrying.mayTake(player, slot);
    }
}
