//#if MC >= 1.20.5
package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Weapon knockback times the handling ratio (DESIGN.md 10.2). */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityKnockback {
    @Inject(method = "getKnockback", at = @At("RETURN"), cancellable = true)
    private void gb$knockback(Entity target, DamageSource source, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof Player player) cir.setReturnValue(ItemLaws.knockback(player, cir.getReturnValueF()));
    }
}
//#endif
