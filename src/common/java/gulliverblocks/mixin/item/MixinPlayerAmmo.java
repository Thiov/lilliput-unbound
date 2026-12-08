package gulliverblocks.mixin.item;

import gulliverblocks.item.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The ammo window (DESIGN.md 10.2; round 3, D157): a launcher only finds ammo within one lattice of its own scale. */
@Mixin(Player.class)
public abstract class MixinPlayerAmmo {
    @Inject(method = "getProjectile", at = @At("RETURN"), cancellable = true)
    private void gb$r3tAmmo(ItemStack heldWeapon, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack found = cir.getReturnValue();
        ItemStack fitting = Containers.ammo((Player) (Object) this, heldWeapon, found);
        if (fitting != found) cir.setReturnValue(fitting);
    }
}
