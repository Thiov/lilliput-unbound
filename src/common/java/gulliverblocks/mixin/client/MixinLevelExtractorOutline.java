//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeTargeting;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The outline of a lattice hit (DESIGN.md 9.1, 14.5): the hit block's own
 * shape in its lattice, given to vanilla's outline drawing in world units.
 */
@Mixin(LevelExtractor.class)
public abstract class MixinLevelExtractorOutline {
    @Inject(method = "extractBlockOutline", at = @At("HEAD"), cancellable = true)
    private void gb$p4bLatticeOutline(Camera camera, LevelRenderState levelRenderState, CallbackInfo ci) {
        if (LatticeTargeting.extractOutline(camera, levelRenderState)) ci.cancel();
    }
}
//#endif
