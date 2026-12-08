package gulliverblocks.mixin;

import gulliverblocks.life.FrameBehaviors;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

/**
 * The POI bridge for declarative behaviours (P7, D135): a behaviour built
 * from a lambda of one of the block-and-POI behaviour classes (AcquirePoi,
 * ValidateNearbyPoi, ...) is wrapped so that it runs in a framed mob's frame
 * (see {@link FrameBehaviors}).
 */
@Mixin(BehaviorBuilder.class)
public abstract class MixinBehaviorBuilderP7 {
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "create(Ljava/util/function/Function;)Lnet/minecraft/world/entity/ai/behavior/OneShot;", at = @At("RETURN"), cancellable = true)
    private static void gb$p7bFramedBehavior(Function builder, CallbackInfoReturnable<OneShot> cir) {
        OneShot made = cir.getReturnValue();
        OneShot wrapped = FrameBehaviors.wrap(made, builder);
        if (wrapped != made) cir.setReturnValue(wrapped);
    }
}
