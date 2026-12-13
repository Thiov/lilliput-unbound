package gulliverblocks.mixin.projectile;

import gulliverblocks.api.ItemScale;
import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Arrows and tridents of a scale (round 6, D345-D347): picked up they give back their own stack at their scale
 * (an arrow exported from a lattice dispenser carries a lattice-local stack, stamped here); their hit damage is
 * vanilla's for their speed in their own frame (the entity half of a hit runs in world units, D140), the size rule
 * on top is ProjectileScale.damageFactor's.
 */
@Mixin(AbstractArrow.class)
public abstract class MixinAbstractArrowScaleR6P {
    //#if MC >= 1.20.5
    @Inject(method = "getPickupItem", at = @At("RETURN"), cancellable = true)
    private void gb$r6pPickup(CallbackInfoReturnable<ItemStack> cir) {
        int k = ProjectileScale.lattice((AbstractArrow) (Object) this);
        ItemStack s = cir.getReturnValue();
        if (k != 0 && !s.isEmpty() && ItemScale.of(s) == 0) cir.setReturnValue(ItemScale.with(s, k));
    }
    //#endif

    @Redirect(method = "onHitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;", ordinal = 0))
    private Vec3 gb$r6pFrameSpeed(AbstractArrow self) {
        return ProjectileScale.frameVelocity(self, self.getDeltaMovement());
    }
}
