package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeTicks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lattice levels: the random-tick budget per lattice (DESIGN.md 19), and
 * no scheduled block or fluid ticks in the band rows of a page (5.3, D176;
 * whole band chunks of a tile are kept from ticking by the level itself).
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelP8Ticks {
    @Inject(method = "tickChunk", at = @At("HEAD"), cancellable = true)
    private void gb$p8sBudget(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
        if ((Object) this instanceof LatticeLevel l && !LatticeTicks.beginChunk(l)) ci.cancel();
    }

    @Inject(method = "tickChunk", at = @At("RETURN"))
    private void gb$p8sBudgetEnd(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
        if ((Object) this instanceof LatticeLevel l) LatticeTicks.endChunk(l);
    }

    @Inject(method = "tickBlock", at = @At("HEAD"), cancellable = true)
    private void gb$p8sBandBlockTick(BlockPos pos, Block block, CallbackInfo ci) {
        if (LatticeTicks.pageBand((ServerLevel) (Object) this, pos.getY())) {
            LatticeTicks.bandBlockTicks++;
            ci.cancel();
        }
    }

    @Inject(method = "tickFluid", at = @At("HEAD"), cancellable = true)
    private void gb$p8sBandFluidTick(BlockPos pos, Fluid fluid, CallbackInfo ci) {
        if (LatticeTicks.pageBand((ServerLevel) (Object) this, pos.getY())) {
            LatticeTicks.bandFluidTicks++;
            ci.cancel();
        }
    }
}
