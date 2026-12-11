package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A fox doesn't eat food in its mouth that is more than 8 times its size (round 8, D392). */
@Mixin(Fox.class)
public abstract class MixinFoxEatR8E {
    @Inject(method = "canEat", at = @At("HEAD"), cancellable = true)
    private void gb$r8eFoxTooBig(ItemStack inMouth, CallbackInfoReturnable<Boolean> cir) {
        if (!MobGear.usable((Fox) (Object) this, inMouth)) cir.setReturnValue(false);
    }
}
