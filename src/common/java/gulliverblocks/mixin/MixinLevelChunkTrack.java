package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every block change in a lattice level reaches the players who see its
 * chunk (DESIGN.md 15), whatever the write's flags: octree splits and joins
 * write without client updates (D19) but still change what is drawn.
 */
@Mixin(LevelChunk.class)
public abstract class MixinLevelChunkTrack {
    @Shadow
    @Final
    private Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void gb$trackLatticeBlock(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
        if (cir.getReturnValue() != null && this.level instanceof LatticeLevel l) LatticeChunkTracker.onBlockChanged(l, pos);
    }
}
