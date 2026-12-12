//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.version.SideEffects;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.level.chunk.LevelChunk;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** Before 1.21.2 the server's block write hands its update flags to the chunk write (version/SideEffects, D445). */
//$$ @Mixin(Level.class)
//$$ public abstract class MixinLevelSideEffectsClassic {
//$$     @Redirect(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
//$$     private BlockState gb$sideEffectFlags(LevelChunk chunk, BlockPos pos, BlockState state, boolean moving, BlockPos p, BlockState s, int flags,
//$$                                           int limit) {
//$$         if (((Level) (Object) this).isClientSide) return chunk.setBlockState(pos, state, moving);
//$$         int before = SideEffects.current;
//$$         SideEffects.current = flags;
//$$         try {
//$$             return chunk.setBlockState(pos, state, moving);
//$$         } finally {
//$$             SideEffects.current = before;
//$$         }
//$$     }
//$$ }
//#endif
