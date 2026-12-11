package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.entity.monster.zombie.Drowned;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A drowned doesn't throw a trident too big for it (round 7, D376): its trident goal checks the main hand by itself. */
@Mixin(targets = "net.minecraft.world.entity.monster.zombie.Drowned$DrownedTridentAttackGoal")
public abstract class MixinDrownedTridentGoalR7E {
    @Shadow
    @Final
    private Drowned drowned;

    @Inject(method = "canUse", at = @At("RETURN"), cancellable = true)
    private void gb$r7eUsableTrident(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !MobGear.usable(drowned, drowned.getMainHandItem())) cir.setReturnValue(false);
    }
}
