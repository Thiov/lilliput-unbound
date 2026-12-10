package gulliverblocks.mixin;

import gulliverblocks.matter.Carry;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A mob's death: its loot is carried at the killer's scale when too big for
 * the killer (D247). The whole of {@code die}, since NeoForge adds the
 * captured drops after {@code dropAllDeathLoot}.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityCarry {
    @Inject(method = "die", at = @At("HEAD"))
    private void gb$r5CarryDieBegin(DamageSource source, CallbackInfo ci) {
        Carry.begin(source.getEntity());
    }

    @Inject(method = "die", at = @At("RETURN"))
    private void gb$r5CarryDieEnd(DamageSource source, CallbackInfo ci) {
        Carry.end();
    }
}
