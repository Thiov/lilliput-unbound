package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A totem of undying too big to hold (more than 8 times its holder, D310) doesn't save it (D311): it has no death protection. */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityTotemR6 {
    //#if MC >= 1.21.2
    @Redirect(method = "checkTotemDeathProtection", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
    private Object gb$r6iTotem(ItemStack stack, DataComponentType<?> type) {
        if (!ItemLaws.canHold((LivingEntity) (Object) this, stack)) return null;
        return stack.get(type);
    }
    //#else
    //$$ // before 1.21.2 the totem is the item itself (no death protection component)
    //$$ @Redirect(method = "checkTotemDeathProtection", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    //$$ private boolean gb$r6iTotem(ItemStack stack, net.minecraft.world.item.Item item) {
    //$$     return ItemLaws.canHold((LivingEntity) (Object) this, stack) && stack.is(item);
    //$$ }
    //#endif
}
