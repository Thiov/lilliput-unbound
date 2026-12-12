package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Gameplay light queries in a world with fine content see the light of every
 * scale at that spot (DESIGN.md 6.6, D32): a 1/8 torch lights its
 * surroundings in the world's eyes exactly as far as it does at 1/8.
 * Lattice levels compose their own queries (LatticeLevel).
 */
@Mixin(ServerLevel.class)
//#if MC >= 26.1
public abstract class MixinServerLevelLight {
//#else
//$$ // Before 26.1 Fabric ships intermediary names: these overrides of the getter's defaults are renamed with it only when
//$$ // the mixin declares the interface they override (tiny-remapper follows the class hierarchy, not the mixin target; D418)
//$$ public abstract class MixinServerLevelLight implements net.minecraft.world.level.BlockAndTintGetter {
//#endif
    public int getBrightness(LightLayer layer, BlockPos pos) {
        ServerLevel self = (ServerLevel) (Object) this;
        LatticeWorld w = self instanceof LatticeLevel ? null : LatticeWorld.composing(self);
        if (w == null) return self.getLightEngine().getLayerListener(layer).getLightValue(pos);
        return w.composedLight(layer, 0, new Cell(0, pos.getX(), pos.getY(), pos.getZ()));
    }

    public int getRawBrightness(BlockPos pos, int darkening) {
        ServerLevel self = (ServerLevel) (Object) this;
        LatticeWorld w = self instanceof LatticeLevel ? null : LatticeWorld.composing(self);
        if (w == null) return self.getLightEngine().getRawBrightness(pos, darkening);
        Cell c = new Cell(0, pos.getX(), pos.getY(), pos.getZ());
        return Math.max(w.composedLight(LightLayer.SKY, 0, c) - darkening, w.composedLight(LightLayer.BLOCK, 0, c));
    }
}
