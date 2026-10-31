package gulliverblocks.mixin;

import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla burn odds of a coarser owner (Appendix B fire escalation). */
@Mixin(FireBlock.class)
public interface FireBlockAccessor {
    @Invoker("getBurnOdds")
    int gb$burnOdds(BlockState state);
}
