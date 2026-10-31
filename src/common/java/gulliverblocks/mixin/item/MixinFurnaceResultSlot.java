package gulliverblocks.mixin.item;

import gulliverblocks.item.StampedView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A lattice furnace's result slot sees it through the stamping view, so
 * vanilla's {@code instanceof AbstractFurnaceBlockEntity} check misses it:
 * award the recipes and experience through the view's block entity.
 */
@Mixin(FurnaceResultSlot.class)
public abstract class MixinFurnaceResultSlot {
    @Shadow
    @Final
    private Player player;

    @Inject(method = "checkTakeAchievements", at = @At("TAIL"))
    private void gb$latticeFurnace(ItemStack carried, CallbackInfo ci) {
        if (this.player instanceof ServerPlayer sp && ((Slot) (Object) this).container instanceof StampedView v
                && v.inner() instanceof AbstractFurnaceBlockEntity furnace) {
            furnace.awardUsedRecipesAndPopExperience(sp);
        }
    }
}
