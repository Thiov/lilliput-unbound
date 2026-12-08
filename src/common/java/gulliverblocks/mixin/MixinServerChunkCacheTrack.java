package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Light changes of lattice levels reach the players who see them (D163):
 * vanilla broadcasts a chunk's light to the players tracking it, and a
 * lattice level has none.
 */
@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCacheTrack {
    @Shadow
    @Final
    public ServerLevel level;

    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void gb$r3cLatticeLight(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        if (this.level instanceof LatticeLevel l) LatticeChunkTracker.onLightChanged(l, layer, pos);
    }
}
