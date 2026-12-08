package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeGoldenImages;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The golden-image harness holds block light steady: vanilla lets it
 * flicker by a random amount every tick, which at night is most of what a
 * picture shows. Only with {@code -Dgulliver_blocks.golden=true}.
 */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class MixinLightmapGolden {
    @Shadow
    private float blockLightFlicker;

    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$r4cSteadyBlockLight(CallbackInfo ci) {
        if (LatticeGoldenImages.ENABLED) this.blockLightFlicker = 0.0F;
    }
}
