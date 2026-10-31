package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientLatticeLevel;
import gulliverblocks.client.LatticeRenderer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A light change in a client lattice level re-meshes that lattice section,
 * not the world section with the same coordinates (vanilla tells the
 * world's renderer directly, DESIGN.md 14.3).
 */
@Mixin(ClientChunkCache.class)
public abstract class MixinClientChunkCacheLattice {
    @Shadow
    @Final
    private ClientLevel level;

    @Inject(method = "onLightUpdate", at = @At("HEAD"), cancellable = true)
    private void gb$latticeLight(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        if (this.level instanceof ClientLatticeLevel l) {
            LatticeRenderer.lightChanged(l, pos);
            ci.cancel();
        }
    }
}
