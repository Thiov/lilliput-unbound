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

    /** What spills out of a destroyed container item (a bundle, a shulker box) has the container's scale (10.4; round 3, D156). */
    //#if MC >= 26.1 || MC < 1.20.5
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "onContainerDestroyed", at = @At("HEAD"), argsOnly = true)
    private static java.util.stream.Stream<ItemStack> gb$r3tSpill(java.util.stream.Stream<ItemStack> contents, net.minecraft.world.entity.item.ItemEntity container) {
        int k = ItemScale.of(container.getItem());
        return k == 0 ? contents : contents.map(stack -> ItemScale.with(stack, k));
    }
    //#else
    //$$ /** Before 26.1 the contents come as an Iterable (each stack a copy the caller made). */
    //$$ @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "onContainerDestroyed", at = @At("HEAD"), argsOnly = true)
    //$$ private static Iterable<ItemStack> gb$r3tSpill(Iterable<ItemStack> contents, net.minecraft.world.entity.item.ItemEntity container) {
    //$$     int k = ItemScale.of(container.getItem());
    //$$     if (k == 0) return contents;
    //$$     java.util.List<ItemStack> scaled = new java.util.ArrayList<>();
    //$$     for (ItemStack stack : contents) scaled.add(ItemScale.with(stack, k));
    //$$     return scaled;
    //$$ }
    //#endif
}
