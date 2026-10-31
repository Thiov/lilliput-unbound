package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A shield blocks only attackers whose size is at most twice its scale (DESIGN.md 10.2). */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityShield {
    @Inject(method = "applyItemBlocking", at = @At("HEAD"), cancellable = true)
    private void gb$shieldSize(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
        if (!ItemLaws.shieldBlocks((LivingEntity) (Object) this, source)) cir.setReturnValue(0.0F);
    }
}
