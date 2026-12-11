package gulliverblocks.mixin.family;

import gulliverblocks.family.Insertion;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What a lattice block hands to the player during a framed use is matter of its lattice (D366). */
@Mixin(Inventory.class)
public abstract class MixinInventoryHandedR7B {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"))
    private void gb$r7bAdd(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Insertion.handed(player, stack);
    }

    @Inject(method = "setItem", at = @At("HEAD"))
    private void gb$r7bSetItem(int slot, ItemStack stack, CallbackInfo ci) {
        Insertion.handed(player, stack);
    }
}
