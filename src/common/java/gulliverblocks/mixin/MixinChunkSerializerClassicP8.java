//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.migrate.Migration;
//$$ import net.minecraft.nbt.CompoundTag;
//$$ import net.minecraft.nbt.ListTag;
//$$ import net.minecraft.nbt.Tag;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.entity.ai.village.poi.PoiManager;
//$$ import net.minecraft.world.level.ChunkPos;
//$$ import net.minecraft.world.level.chunk.ProtoChunk;
//$$ import net.minecraft.world.level.chunk.storage.ChunkSerializer;
//#if MC >= 1.20.5
//$$ import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
//#endif
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ import java.util.ArrayList;
//$$ import java.util.List;
//$$
//$$ /**
//$$  * 1.x block entities of a chunk being read are queued for migration and left out (P8 ship), before 1.21.2: the chunk
//$$  * is read straight from its tag (ChunkSerializer), whose block entity list is filtered in place.
//$$  */
//$$ @Mixin(ChunkSerializer.class)
//$$ public abstract class MixinChunkSerializerClassicP8 {
//$$     @Inject(method = "read", at = @At("HEAD"))
    //#if MC >= 1.20.5
//$$     private static void gb$p8sLegacyBlockEntities(ServerLevel level, PoiManager poiManager, RegionStorageInfo regionStorageInfo, ChunkPos pos,
    //#else
//$$     private static void gb$p8sLegacyBlockEntities(ServerLevel level, PoiManager poiManager, ChunkPos pos,
    //#endif
//$$                                                   CompoundTag tag, CallbackInfoReturnable<ProtoChunk> cir) {
//$$         ListTag list = tag.getList("block_entities", Tag.TAG_COMPOUND);
//$$         if (list.isEmpty()) return;
//$$         List<CompoundTag> entries = new ArrayList<>(list.size());
//$$         for (Tag t : list) entries.add((CompoundTag) t);
//$$         int before = entries.size();
//$$         Migration.onChunkRead(level, entries);
//$$         if (entries.size() == before) return;
//$$         list.clear();
//$$         list.addAll(entries);
//$$     }
//$$ }
//#endif
