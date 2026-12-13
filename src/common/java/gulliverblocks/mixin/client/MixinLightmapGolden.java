package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeGoldenImages;
//#if MC >= 26.1
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
//#else
//$$ import net.minecraft.client.renderer.LightTexture;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The golden-image harness holds block light steady: vanilla lets it
 * flicker by a random amount every tick, which at night is most of what a
 * picture shows. Only with {@code -Dlilliput_unbound.golden=true}.
 */
//#if MC >= 26.1
@Mixin(LightmapRenderStateExtractor.class)
public abstract class MixinLightmapGolden {
    @Shadow
    private float blockLightFlicker;

    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$r4cSteadyBlockLight(CallbackInfo ci) {
        if (LatticeGoldenImages.ENABLED) this.blockLightFlicker = 0.0F;
    }
//#else
//$$ @Mixin(LightTexture.class)
//$$ public abstract class MixinLightmapGolden {
//$$     @Shadow
//$$     private float blockLightRedFlicker;
//$$
//$$     @Inject(method = "tick", at = @At("TAIL"))
//$$     private void gb$r4cSteadyBlockLight(CallbackInfo ci) {
//$$         if (LatticeGoldenImages.ENABLED) this.blockLightRedFlicker = 0.0F;
//$$     }
//#endif
}
