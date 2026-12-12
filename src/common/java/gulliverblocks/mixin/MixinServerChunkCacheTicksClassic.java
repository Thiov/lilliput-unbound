//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.lattice.LatticeLevel;
//$$ import net.minecraft.server.level.ChunkMap;
//$$ import net.minecraft.server.level.ServerChunkCache;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.level.ChunkPos;
//$$ import net.minecraft.world.level.NaturalSpawner;
//$$ import net.minecraft.world.level.chunk.LevelChunk;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Before 1.21.5 a chunk's random ticks need a player within spawning range; lattice levels have no players (their
//$$  * players are the world's), so their ticking chunks tick blocks as every ticking chunk does on the newer versions
//$$  * (D446). Natural spawning stays the newer versions' rule there: never in a lattice level (lattice life spawns its own).
//$$  */
//$$ @Mixin(ServerChunkCache.class)
//$$ public abstract class MixinServerChunkCacheTicksClassic {
//$$     @Shadow
//$$     @Final
//$$     ServerLevel level;
//$$
//$$     @Redirect(method = "tickChunks", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/server/level/ChunkMap;anyPlayerCloseEnoughForSpawning(Lnet/minecraft/world/level/ChunkPos;)Z"))
//$$     private boolean gb$latticeChunksTick(ChunkMap map, ChunkPos pos) {
//$$         return level instanceof LatticeLevel || ((gulliverblocks.mixin.ChunkMapSpawnInvokerClassic) map).gb$anyPlayerCloseEnoughForSpawning(pos);
//$$     }
//$$
//$$     @Redirect(method = "tickChunks", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/level/NaturalSpawner;spawnForChunk(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnState;ZZZ)V"))
//$$     private void gb$noLatticeSpawns(ServerLevel l, LevelChunk chunk, NaturalSpawner.SpawnState state, boolean friendly, boolean enemies,
//$$                                     boolean persistent) {
//$$         if (!(l instanceof LatticeLevel)) NaturalSpawner.spawnForChunk(l, chunk, state, friendly, enemies, persistent);
//$$     }
//$$ }
//#endif
