package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.Trusted;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A marker overwritten by anything but the octree is queued for repair (DESIGN.md 18). */
@Mixin(LevelChunk.class)
public abstract class MixinLevelChunk {
    @Shadow
    @Final
    private Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void gb$markerOverwritten(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
        if (!(this.level instanceof ServerLevel server)) return;
        boolean trusted = Trusted.chunkWritten(server, pos);
        BlockState old = cir.getReturnValue();
        if (old != null) LatticeWorld.onWorldWrite(server, pos.immutable(), old, state);
        if (trusted || old == null || !LatticeMarkerBlock.is(old) || old.getBlock() == state.getBlock()) return;
        LatticeWorld.onMarkerOverwritten(server, pos.immutable(), old);
    }
}
