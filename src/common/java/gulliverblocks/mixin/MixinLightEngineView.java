package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.seam.LightView;
import gulliverblocks.seam.TornReads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.chunk.MissingPaletteEntryException;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The light engines of fine lattice levels see the solid blocks of coarser
 * lattices where their own chunks store air (DESIGN.md 6.6, D39, D150):
 * light doesn't travel through the world's floor or a normal wall.
 */
@Mixin(LightEngine.class)
public abstract class MixinLightEngineView {
    @Shadow
    @Final
    protected LightChunkGetter chunkSource;

    /** D402: a read that meets a torn palette (a write on another thread) is repeated instead of killing the light task. */
    @Redirect(method = "getState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LightChunk;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r9TornRead(LightChunk chunk, BlockPos pos) {
        try {
            return chunk.getBlockState(pos);
        } catch (MissingPaletteEntryException torn) {
            return TornReads.read(() -> chunk.getBlockState(pos), Blocks.AIR.defaultBlockState());
        }
    }

    @Inject(method = "getState", at = @At("RETURN"), cancellable = true)
    private void gb$r3mView(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        BlockState stored = cir.getReturnValue();
        if (!stored.isAir() || !(this.chunkSource.getLevel() instanceof LatticeLevel l) || l.lattice() >= 0) return;
        BlockState view = LightView.view(l, pos, stored);
        if (view != stored) cir.setReturnValue(view);
    }
}
