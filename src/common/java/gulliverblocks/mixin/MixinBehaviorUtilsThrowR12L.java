package gulliverblocks.mixin;

import gulliverblocks.matter.DropVelocity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An item a mob throws to someone (villagers' trades and gifts, piglins' barter, allays, copper golems) at its size
 * (round 12, D436): it leaves the hand below the eyes in the thrower's units and flies at vanilla's speed in the
 * smaller of the thrower's and the item's units.
 */
@Mixin(BehaviorUtils.class)
public abstract class MixinBehaviorUtilsThrowR12L {
    @Inject(method = "throwItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;F)V",
            at = @At("HEAD"))
    private static void gb$r12lThrowBegin(LivingEntity thrower, ItemStack item, Vec3 target, Vec3 velocity, float hand, CallbackInfo ci) {
        DropVelocity.beginHand(thrower);
    }

    @Inject(method = "throwItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;F)V",
            at = @At("RETURN"))
    private static void gb$r12lThrowEnd(LivingEntity thrower, ItemStack item, Vec3 target, Vec3 velocity, float hand, CallbackInfo ci) {
        DropVelocity.end();
    }
}
