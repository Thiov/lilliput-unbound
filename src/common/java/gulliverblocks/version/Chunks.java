//#if MC < 1.21.2
//$$ package gulliverblocks.version;
//$$
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.level.ChunkPos;
//$$
//$$ /** 1.21.2's ServerLevel.areEntitiesActuallyLoadedAndTicking before 1.21.2: entities loaded and the chunk entity-ticking. */
//$$ public final class Chunks {
//$$     private Chunks() {}
//$$
//$$     public static boolean entitiesTicking(ServerLevel level, ChunkPos pos) {
//$$         return level.areEntitiesLoaded(pos.toLong()) && level.isNaturalSpawningAllowed(pos);
//$$     }
//$$ }
//#endif
