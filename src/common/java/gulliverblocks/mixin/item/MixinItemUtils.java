package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Containers of things carry their contents at their own scale (DESIGN.md
 * 10.4): filling a bucket, bottle or bowl (water, lava, milk, honey, stew,
 * potions) goes through {@code ItemUtils.createFilledResult}, whose filled
 * result gets the empty container's scale. A 1/8 bucket holds a 1/8 source.
 */
@Mixin(ItemUtils.class)
public abstract class MixinItemUtils {
    @Inject(method = "createFilledResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), cancellable = true)
    private static void gb$fillAtScale(ItemStack empty, Player player, ItemStack filled, boolean limitCreative, CallbackInfoReturnable<ItemStack> cir) {
        int k = ItemScale.of(empty);
        if (k != ItemScale.of(filled) && !filled.isEmpty()) {
            cir.setReturnValue(ItemUtils.createFilledResult(empty, player, ItemScale.with(filled, k), limitCreative));
        }
    }
}
