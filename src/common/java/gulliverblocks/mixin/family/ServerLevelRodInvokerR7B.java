package gulliverblocks.mixin.family;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

/** Self-test: vanilla's lightning rod search of a level (D369). */
@Mixin(ServerLevel.class)
public interface ServerLevelRodInvokerR7B {
    @Invoker("findLightningRod")
    Optional<BlockPos> gb$r7bFindLightningRod(BlockPos center);
}
