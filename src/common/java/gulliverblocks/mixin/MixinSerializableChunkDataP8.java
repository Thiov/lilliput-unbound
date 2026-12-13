//#if MC >= 1.21.2
package gulliverblocks.mixin;

import gulliverblocks.migrate.Migration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** A chunk read from disk hands its Lilliput Unbound 1.x block entities to the migration (DESIGN.md 18). */
@Mixin(SerializableChunkData.class)
public abstract class MixinSerializableChunkDataP8 {
    @Shadow
    @Final
    private List<CompoundTag> blockEntities;

    @Inject(method = "read", at = @At("HEAD"))
    private void gb$p8sLegacyBlockEntities(ServerLevel level, PoiManager poiManager, RegionStorageInfo regionStorageInfo, ChunkPos pos,
                                           CallbackInfoReturnable<ProtoChunk> cir) {
        Migration.onChunkRead(level, this.blockEntities);
    }
}
//#endif
