package gulliverblocks.mixin;

import gulliverblocks.matter.Brushing;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** A brush on a scaled block keeps brushing it (D533). */
@Mixin(BrushItem.class)
public abstract class MixinBrushItemR13 {
    @Inject(method = "useOn", at = @At("RETURN"))
    private void gb$r13Used(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Brushing.used(context.getPlayer());
    }

    @Inject(method = "onUseTick", at = @At("HEAD"), cancellable = true)
    private void gb$r13Tick(Level level, LivingEntity user, ItemStack stack, int remaining, CallbackInfo ci) {
        if (Brushing.tick((BrushItem) (Object) this, level, user, stack, remaining)) ci.cancel();
    }

    @ModifyArg(method = "calculateHitResult", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getHitResultOnViewVector(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/HitResult;"))
    private double gb$r13Range(Entity user, Predicate<Entity> filter, double range) {
        return Brushing.range(user, range);
    }
}
