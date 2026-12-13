package gulliverblocks.mixin.client;

import gulliverblocks.item.WandItem;
import gulliverblocks.network.GBNetwork;
import gulliverblocks.network.WandDial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sneak + scroll with the Lattice Wand in the main hand turns its size dial instead of the hotbar (D303). */
@Mixin(MouseHandler.class)
public abstract class MixinMouseHandlerWandDial {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void gb$r5WandDial(long handle, double xoffset, double yoffset, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        // macOS turns the wheel sideways while shift is held, with its sign kept (owner's test on a Mac, 1.0.1);
        // vanilla's own fallback for the hotbar negates it, which turned the dial the wrong way
        double wheel = yoffset == 0.0D ? xoffset : yoffset;
        if (mc.player == null || mc.gui.screen() != null || wheel == 0.0D || !mc.player.isShiftKeyDown()
                || !(mc.player.getMainHandItem().getItem() instanceof WandItem) || !GBNetwork.toServer.available(WandDial.ID)) return;
        GBNetwork.toServer.send(new WandDial(wheel > 0.0D ? 1 : -1));
        ci.cancel();
    }
}
