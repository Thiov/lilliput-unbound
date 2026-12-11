package gulliverblocks.mixin.family;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's copper cleaning of a bolt, run at a lattice rod (D387). */
@Mixin(LightningBolt.class)
public interface LightningBoltInvokerR8B {
    @Invoker("clearCopperOnLightningStrike")
    static void gb$r8bClearCopper(Level level, BlockPos struckPos) {
        throw new AssertionError();
    }
}
