package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A source's reach counts in its own scale (D427, D428): every consumer's read of a block's power passes through
 * the level's getSignal (doors, lamps, pistons and their quasi-connectivity, dust of both evaluators, diode inputs,
 * torches, rails, modded consumers). The world and the lattice levels run SignalGetter's default here, which knows
 * the asker's side, so a conductor's strong power from finer sources counts only where their powered cell touches
 * the asker (seam/SeamRedstone.signalOf).
 */
@Mixin(ServerLevel.class)
//#if MC >= 26.1
public abstract class MixinServerLevelSignalR12R {
//#else
//$$ // Before 26.1 Fabric ships intermediary names: this override of the getter's default is renamed with it only when
//$$ // the mixin declares the interface it overrides (tiny-remapper follows the class hierarchy, not the mixin target; D418)
//$$ public abstract class MixinServerLevelSignalR12R implements net.minecraft.world.level.SignalGetter {
//#endif
    public int getSignal(BlockPos pos, Direction direction) {
        return gulliverblocks.seam.SeamRedstone.signalOf((ServerLevel) (Object) this, pos, direction, null);
    }
}
