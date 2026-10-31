package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Seam-band chunks of a tile hold copies; they get no random ticks, snow or lightning (DESIGN.md 5.3). */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelBands {
    @Inject(method = "tickChunk", at = @At("HEAD"), cancellable = true)
    private void gb$skipBandChunk(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
        if ((Object) this instanceof LatticeLevel l && l.isBandChunk(chunk.getPos().x(), chunk.getPos().z())) ci.cancel();
    }
}
