package gulliverblocks.mixin;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.frame.Surfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Maps show scaled builds (D344): a marker (a split cell of finer blocks, a cover under a big block) has the map colour
 * of the block it stands for (the cover's owner, the most common block of a split cell), not none, which maps looked
 * through to the ground below.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class MixinBlockStateMapColorR6E {
    @Inject(method = "getMapColor", at = @At("HEAD"), cancellable = true)
    private void gb$r6eMarkerMapColor(BlockGetter getter, BlockPos pos, CallbackInfoReturnable<MapColor> cir) {
        BlockState self = (BlockState) (Object) this;
        if (!LatticeMarkerBlock.is(self) || !(getter instanceof Level level)) return;
        BlockState real = Surfaces.surface(level, pos, self);
        if (real != self && !LatticeMarkerBlock.is(real)) cir.setReturnValue(real.getMapColor(getter, pos));
    }
}
