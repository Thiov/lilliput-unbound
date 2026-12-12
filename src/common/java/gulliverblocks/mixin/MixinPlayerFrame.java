package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A framed player's damage and falls are deferred before the player's own
 * rules run (D115): {@code Player.hurtServer} scales damage by difficulty
 * and {@code Player.causeFallDamage} counts the fall statistic before
 * calling up, so deferring only in {@code LivingEntity} (D47) would apply
 * both twice, once inside the frame and once in the replay after it.
 */
@Mixin(Player.class)
public abstract class MixinPlayerFrame {
    //#if MC >= 1.21.2
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void gb$p3bDeferHurt(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$p3bDeferHurt(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (ScaleFrame.deferHurt((Player) (Object) this, source, damage)) cir.setReturnValue(false);
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$p3bDeferFall(double fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ private void gb$p3bDeferFall(float fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
    //#endif
        if (ScaleFrame.deferFall((Player) (Object) this, fallDistance, damageModifier, source)) cir.setReturnValue(false);
    }
}
