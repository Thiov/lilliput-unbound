//#if MC >= 1.21.2
package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.UseRemainder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The bowl, bottle or bucket left after eating or drinking has the scale of
 * what was consumed (DESIGN.md 10.4): a 1/8 stew leaves a 1/8 bowl.
 */
@Mixin(ItemStack.class)
public abstract class MixinItemStackRemainder {
    /** Per thread: the client and an integrated server both finish using items. */
    @Unique
    private static final ThreadLocal<Integer> gb$usedScale = ThreadLocal.withInitial(() -> 0);

    @Inject(method = "applyAfterUseComponentSideEffects", at = @At("HEAD"))
    private void gb$rememberScale(LivingEntity user, ItemStack before, CallbackInfoReturnable<ItemStack> cir) {
        gb$usedScale.set(ItemScale.of(before));
    }

    @Redirect(method = "applyAfterUseComponentSideEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/component/UseRemainder;convertIntoRemainder(Lnet/minecraft/world/item/ItemStack;IZLnet/minecraft/world/item/component/UseRemainder$OnExtraCreatedRemainder;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$remainderAtScale(UseRemainder remainder, ItemStack used, int countBefore, boolean infinite, UseRemainder.OnExtraCreatedRemainder extra) {
        int k = gb$usedScale.get();
        gb$usedScale.set(0);
        if (k == 0) return remainder.convertIntoRemainder(used, countBefore, infinite, extra);
        ItemStack out = remainder.convertIntoRemainder(used, countBefore, infinite, e -> extra.apply(ItemScale.with(e, k)));
        return out == used ? out : ItemScale.with(out, k);
    }
}
//#endif
