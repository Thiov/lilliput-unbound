package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import gulliverblocks.item.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A grindstone's experience is volume (DESIGN.md 8.1, D72; round 4, D213):
 * disenchanting an item of scale k at a grindstone of lattice j gives the
 * vanilla amount x 8^(k - j), rounded stochastically (the orb's export out
 * of lattice j multiplies by 8^j). Without this one enchanted sword pressed
 * into 512 1/8 swords gave 512 times its experience. The target is the
 * result slot, an anonymous class of {@code GrindstoneMenu} on both loaders.
 */
@Mixin(targets = "net.minecraft.world.inventory.GrindstoneMenu$4")
public abstract class MixinGrindstoneResultSlot {
    @Unique
    private int gb$r4tScale = Integer.MIN_VALUE;

    @Inject(method = "getExperienceAmount", at = @At("HEAD"))
    private void gb$r4tXpStart(Level level, CallbackInfoReturnable<Integer> cir) {
        gb$r4tScale = Integer.MIN_VALUE;
    }

    @Inject(method = "getExperienceFromItem", at = @At("HEAD"))
    private void gb$r4tXpItem(ItemStack item, CallbackInfoReturnable<Integer> cir) {
        if (!item.isEmpty()) gb$r4tScale = ItemScale.of(item);
    }

    @Inject(method = "getExperienceAmount", at = @At("RETURN"), cancellable = true)
    private void gb$r4tXp(Level level, CallbackInfoReturnable<Integer> cir) {
        if (gb$r4tScale == Integer.MIN_VALUE) return;
        int vanilla = cir.getReturnValueI();
        int scaled = Containers.grindstoneXp(vanilla, gb$r4tScale, level);
        if (scaled != vanilla) cir.setReturnValue(scaled);
    }
}
