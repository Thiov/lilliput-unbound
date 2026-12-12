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
//$$ /**
//$$  * Before 1.21.2 the chunk write honours the flags "skip block-entity side effects" and "skip onPlace" of the block
//$$  * write that called it (version/SideEffects, D445): the inert mirror copies of tile bands and structure writes.
//$$  */
//$$ @Mixin(LevelChunk.class)
//$$ public abstract class MixinLevelChunkSideEffectsClassic {
//$$     @Redirect(method = "setBlockState", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/block/state/BlockState;onRemove(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
//$$     private void gb$quietRemove(BlockState old, Level level, BlockPos pos, BlockState now, boolean moving) {
//$$         // the block entity goes first: onRemove then finds nothing to spill, and still tells the neighbours
//$$         if ((SideEffects.current & SideEffects.SKIP_BLOCK_ENTITY_SIDEEFFECTS) != 0 && old.hasBlockEntity() && !old.is(now.getBlock()))
//$$             level.removeBlockEntity(pos);
//$$         old.onRemove(level, pos, now, moving);
//$$     }
//$$
//$$     @Redirect(method = "setBlockState", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/block/state/BlockState;onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
//$$     private void gb$quietPlace(BlockState now, Level level, BlockPos pos, BlockState old, boolean moving) {
//$$         if ((SideEffects.current & SideEffects.SKIP_ON_PLACE) == 0) now.onPlace(level, pos, old, moving);
//$$     }
//$$ }
//#endif
