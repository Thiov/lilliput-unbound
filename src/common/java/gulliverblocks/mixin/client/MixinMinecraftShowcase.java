//#if MC >= 26.3
package gulliverblocks.mixin.client;

import gulliverblocks.client.ShowcaseTour;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The showcase tour records the frame the game renderer just finished (before it is blitted and presented), at most
 * once per video frame of game time (ShowcaseTour). Does nothing unless {@code -Dlilliput_unbound.showcase=true}.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftShowcase {
    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render()V", shift = At.Shift.AFTER))
    private void gb$showcaseFrame(boolean advanceGameTime, CallbackInfo ci) {
        if (ShowcaseTour.ENABLED) ShowcaseTour.afterRender((Minecraft) (Object) this);
    }
}
//#endif
