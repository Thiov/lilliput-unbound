package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.matter.Escalation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fire across scales (DESIGN.md Appendix B): a fine fire may set a coarser owner on fire, a coarser fire the fine content of a split cell. */
@Mixin(FireBlock.class)
public abstract class MixinFireBlock {
    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$escalate(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if ((!(level instanceof LatticeLevel l) || l.lattice() < 0) && level.canSpreadFireAround(pos)) Escalation.fireTick(level, pos, random);
    }
}
