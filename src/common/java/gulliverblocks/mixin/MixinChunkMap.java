package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.TicketMirror;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {
    @Shadow
    @Final
    private ServerLevel level;

    /** World chunks drive the tickets of the lattice chunks over them. */
    @Inject(method = "onFullChunkStatusChange", at = @At("HEAD"))
    private void gb$mirror(ChunkPos pos, FullChunkStatus status, CallbackInfo ci) {
        TicketMirror.onWorldChunkStatus(this.level, pos, status);
    }

    /** Lattice chunks without data (void neighbours loaded for ticking) are never written to disk. */
    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), cancellable = true)
    private void gb$skipEmptyLatticeChunks(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        if (this.level instanceof LatticeLevel l && !l.index().has(chunk.getPos().x(), chunk.getPos().z())) {
            cir.setReturnValue(false);
        }
    }
}
