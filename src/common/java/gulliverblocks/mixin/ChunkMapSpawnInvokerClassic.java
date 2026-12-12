//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import net.minecraft.server.level.ChunkMap;
//$$ import net.minecraft.world.level.ChunkPos;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** ChunkMap's package-private spawning-range check (MixinServerChunkCacheTicksClassic, before 1.21.2). */
//$$ @Mixin(ChunkMap.class)
//$$ public interface ChunkMapSpawnInvokerClassic {
//$$     @Invoker("anyPlayerCloseEnoughForSpawning")
//$$     boolean gb$anyPlayerCloseEnoughForSpawning(ChunkPos pos);
//$$ }
//#endif
