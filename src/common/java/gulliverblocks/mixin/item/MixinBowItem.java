package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bow draw time times the handling ratio (DESIGN.md 10.2): the power after t ticks is vanilla's power after t / r. */
@Mixin(BowItem.class)
public abstract class MixinBowItem {
    /** Per thread: the client and an integrated server both release bows. */
    @Unique
    private static final ThreadLocal<Double> gb$draw = ThreadLocal.withInitial(() -> 1.0D);

    @Inject(method = "releaseUsing", at = @At("HEAD"))
    //#if MC >= 1.21.2
    private void gb$drawStart(ItemStack stack, Level level, LivingEntity entity, int remaining, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ private void gb$drawStart(ItemStack stack, Level level, LivingEntity entity, int remaining, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
    //#endif
        gb$draw.set(ItemLaws.drawTime(entity, stack));
    }

    @ModifyArg(method = "releaseUsing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BowItem;getPowerForTime(I)F"))
    private int gb$drawTime(int timeHeld) {
        double draw = gb$draw.get();
        gb$draw.set(1.0D);
        return draw == 1.0D ? timeHeld : (int) Math.floor(timeHeld / draw);
    }
}
