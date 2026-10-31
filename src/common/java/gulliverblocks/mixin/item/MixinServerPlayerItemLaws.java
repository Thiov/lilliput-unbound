package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor fit and two-handed slowness, once per player tick (DESIGN.md 10.2). */
@Mixin(ServerPlayer.class)
public abstract class MixinServerPlayerItemLaws {
    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$itemLaws(CallbackInfo ci) {
        ItemLaws.tickPlayer((ServerPlayer) (Object) this);
    }
}
