package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.seam.LightView;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.SkyLightEngine;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sky light in a fine lattice level comes down every column that stores no
 * occluder, also through solid coarser blocks (whose shade is the world
 * engine's, D150). Such a source inside a solid coarser block lights
 * nothing around it: no sky light out of the world's stone.
 */
@Mixin(SkyLightEngine.class)
public abstract class MixinSkyLightEngineView {
    @Unique
    private @Nullable LatticeLevel gb$r3mFine;

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LightChunkGetter;Lnet/minecraft/world/level/lighting/SkyLightSectionStorage;)V", at = @At("RETURN"))
    private void gb$r3mInit(LightChunkGetter chunkSource, SkyLightSectionStorage storage, CallbackInfo ci) {
        // the level is still being constructed here: its lattice is read when used
        if (chunkSource.getLevel() instanceof LatticeLevel l) this.gb$r3mFine = l;
    }

    @Inject(method = "propagateIncrease", at = @At("HEAD"), cancellable = true)
    private void gb$r3mBuriedSource(long fromNode, long increaseData, int fromLevel, CallbackInfo ci) {
        LatticeLevel l = this.gb$r3mFine;
        if (fromLevel == 15 && l != null && l.lattice() < 0 && LightView.buried(l, fromNode)) ci.cancel();
    }
}
