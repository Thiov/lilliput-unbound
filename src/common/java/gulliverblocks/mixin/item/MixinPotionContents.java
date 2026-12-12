//#if MC >= 1.21.2
package gulliverblocks.mixin.item;

import gulliverblocks.item.Portions;
import net.minecraft.world.item.alchemy.PotionContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Potion durations of a sip times taken x D, amplifier unchanged (DESIGN.md 10.3). */
@Mixin(PotionContents.class)
public abstract class MixinPotionContents {
    @ModifyArg(method = "onConsume", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/alchemy/PotionContents;applyToLivingEntity(Lnet/minecraft/world/entity/LivingEntity;F)V"), index = 1)
    private float gb$portion(float durationScale) {
        return Portions.duration(durationScale);
    }
}
//#endif
