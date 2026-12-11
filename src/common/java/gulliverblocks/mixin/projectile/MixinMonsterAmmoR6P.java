package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mob's ammo follows the ammo window of its weapon, as a player's does (round 6, D345; D157). */
@Mixin(Monster.class)
public abstract class MixinMonsterAmmoR6P {
    @Inject(method = "getProjectile", at = @At("RETURN"), cancellable = true)
    private void gb$r6pMobAmmo(ItemStack heldWeapon, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack found = cir.getReturnValue();
        ItemStack fitting = ProjectileScale.mobAmmo((Monster) (Object) this, heldWeapon, found);
        if (fitting != found) cir.setReturnValue(fitting);
    }
}
