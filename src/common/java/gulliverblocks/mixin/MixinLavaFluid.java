package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.matter.Escalation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lava ignition across scales (DESIGN.md Appendix B; round 3, D154): beside vanilla's own, which only sees its own lattice's blocks. */
@Mixin(LavaFluid.class)
public abstract class MixinLavaFluid {
    @Inject(method = "randomTick", at = @At("HEAD"))
    //#if MC >= 1.21.2
    private void gb$r3mIgnite(ServerLevel level, BlockPos pos, FluidState fluidState, RandomSource random, CallbackInfo ci) {
        if ((!(level instanceof LatticeLevel l) || l.lattice() < 0) && level.canSpreadFireAround(pos)) Escalation.lavaTick(level, pos, Escalation.LAVA_RANDOM);
    //#else
    //$$ private void gb$r3mIgnite(net.minecraft.world.level.Level lvl, BlockPos pos, FluidState fluidState, RandomSource random, CallbackInfo ci) {
    //$$     if (!(lvl instanceof ServerLevel level)) return;
    //$$     if ((!(level instanceof LatticeLevel l) || l.lattice() < 0) && level.canSpreadFireAround(pos)) Escalation.lavaTick(level, pos, Escalation.LAVA_RANDOM);
    //#endif
    }
}
