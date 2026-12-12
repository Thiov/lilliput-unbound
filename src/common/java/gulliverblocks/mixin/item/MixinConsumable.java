//#if MC >= 1.21.2
package gulliverblocks.mixin.item;

import gulliverblocks.item.Portions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Portions (DESIGN.md 10.3): a bite of a food or potion not of the eater's
 * scale. The listeners (food, potion contents) scale their effect through
 * {@link Portions}; the other consume effects (cures, teleports) apply only
 * when the bite is worth at least one whole item of the eater's scale;
 * the item stays, with the rest as its portion, when something is left.
 */
@Mixin(Consumable.class)
public abstract class MixinConsumable {
    @Inject(method = "onConsume", at = @At("HEAD"))
    private void gb$biteStart(Level level, LivingEntity user, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        Portions.begin(user, stack);
    }

    @Inject(method = "onConsume", at = @At("RETURN"))
    private void gb$biteEnd(Level level, LivingEntity user, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        Portions.end();
    }

    @Redirect(method = "onConsume", at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private void gb$wholeEffects(List<?> effects, Consumer<Object> action) {
        Portions.Bite b = Portions.current();
        if (b == null || b.whole()) ((List<Object>) effects).forEach(action);
    }

    @Redirect(method = "onConsume", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
    private void gb$consumeRest(ItemStack stack, int amount, LivingEntity owner) {
        if (Portions.finish(stack)) stack.consume(amount, owner);
    }
}
//#endif
