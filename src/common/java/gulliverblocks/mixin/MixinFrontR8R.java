package gulliverblocks.mixin;

import gulliverblocks.seam.Seams;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Which side a diode's or observer's direct update comes from (D383): vanilla's neighborChanged on the block in
 * front carries no source, and a diode being removed is already gone when it arrives. Seams remembers the side for
 * this tick, so a split cell in front tells only the finer blocks on that face.
 */
//#if !FORGE
@Mixin({DiodeBlock.class, ObserverBlock.class})
//#else
//$$ @Mixin(DiodeBlock.class) // MixinObserverFrontForge has the other: they are two names in SRG
//#endif
public abstract class MixinFrontR8R {
    @Inject(method = "updateNeighborsInFront", at = @At("HEAD"))
    private void gb$r8rFront(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        Seams.frontUpdate(level, pos, state);
    }
}
