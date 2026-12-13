//#if FORGE
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.seam.Seams;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.ObserverBlock;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** {@code MixinFrontR8R} for observers where its method has another runtime name than the diodes' (SRG). */
//$$ @Mixin(ObserverBlock.class)
//$$ public abstract class MixinObserverFrontForge {
//$$     @Inject(method = "updateNeighborsInFront", at = @At("HEAD"))
//$$     private void gb$r8rFront(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
//$$         Seams.frontUpdate(level, pos, state);
//$$     }
//$$ }
//#endif
