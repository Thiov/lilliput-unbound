package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemTooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** The scale line of a scaled item's tooltip (DESIGN.md 10.1). */
@Mixin(ItemStack.class)
public abstract class MixinItemStackTooltip {
    @Inject(method = "getTooltipLines", at = @At("RETURN"))
    //#if MC >= 1.20.5
    private void gb$scaleLine(Item.TooltipContext context, @Nullable Player player, TooltipFlag flag, CallbackInfoReturnable<List<Component>> cir) {
    //#else
    //$$ private void gb$scaleLine(@Nullable Player player, TooltipFlag flag, CallbackInfoReturnable<List<Component>> cir) {
    //#endif
        try {
            ItemTooltip.append((ItemStack) (Object) this, player, cir.getReturnValue());
        } catch (UnsupportedOperationException hidden) {
            // a hidden tooltip is an immutable list (the op warning or nothing): leave it
        }
    }
}
