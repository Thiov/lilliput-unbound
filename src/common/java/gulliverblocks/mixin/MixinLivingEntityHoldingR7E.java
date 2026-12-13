package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/**
 * The holding law for mobs (round 7, D376): an item more than 8 times a mob is not its weapon (fist attack: no
 * enchantments, damage bonus, wear or on-hit effects) and the AI doesn't see it in its hands (bow, crossbow and
 * piglin goals ask {@code isHolding}). Players keep D311's own hooks.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityHoldingR7E {
    //#if MC >= 1.20.5
    @Inject(method = "getWeaponItem", at = @At("RETURN"), cancellable = true)
    private void gb$r7eMobWeapon(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack weapon = cir.getReturnValue();
        if (weapon != null && !MobGear.usable((LivingEntity) (Object) this, weapon)) cir.setReturnValue(ItemStack.EMPTY);
    }
    //#endif

    @Inject(method = "isHolding(Ljava/util/function/Predicate;)Z", at = @At("HEAD"), cancellable = true)
    private void gb$r7eMobHolding(Predicate<ItemStack> test, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!MobGear.applies(self)) return;
        ItemStack main = self.getMainHandItem(), off = self.getOffhandItem();
        cir.setReturnValue(MobGear.usable(self, main) && test.test(main) || MobGear.usable(self, off) && test.test(off));
    }
}
