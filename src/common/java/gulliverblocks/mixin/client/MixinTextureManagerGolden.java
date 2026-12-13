package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeGoldenImages;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The golden-image harness counts the steps of the animated textures:
 * they advance once per rendered frame that ran a tick, not once per tick,
 * so only this count says which water frame a picture shows. Counts only
 * with {@code -Dlilliput_unbound.golden=true}.
 */
@Mixin(TextureManager.class)
public abstract class MixinTextureManagerGolden {
    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$r3cCountAnimationSteps(CallbackInfo ci) {
        if (LatticeGoldenImages.ENABLED) LatticeGoldenImages.animationSteps++;
    }
}
