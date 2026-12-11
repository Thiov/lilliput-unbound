package gulliverblocks.mixin;

import gulliverblocks.lattice.Climate;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.LatticeSpawner;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
//#if MC < 26.3
//$$ import net.minecraft.core.Holder;
//$$ import net.minecraft.world.level.biome.Biome;
//#endif
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Natural spawning per lattice (DESIGN.md 7.6, P7 D130-D132): when vanilla's
 * spawner runs on a lattice level, the nearest player is the world's and its
 * distance is counted in lattice blocks; the mobs that live at a spot are
 * the world's there (biome and structures). Mobs whose home is a lattice
 * don't count against the world's own mob cap.
 */
@Mixin(NaturalSpawner.class)
public abstract class MixinNaturalSpawnerP7 {
    //#if MC >= 26.3
    @Shadow
    private static WeightedList<MobSpawnSettings.SpawnerData> mobsAt(ServerLevel level, StructureManager structureManager, ChunkGenerator generator,
                                                                    MobCategory mobCategory, BlockPos pos) {
        throw new AssertionError();
    }
    //#else
    //$$ @Shadow
    //$$ private static WeightedList<MobSpawnSettings.SpawnerData> mobsAt(ServerLevel level, StructureManager structureManager, ChunkGenerator generator,
    //$$                                                                 MobCategory mobCategory, BlockPos pos,
    //$$                                                                 Holder<Biome> biome) {
    //$$     throw new AssertionError();
    //$$ }
    //#endif

    @Redirect(method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getNearestPlayer(DDDDZ)Lnet/minecraft/world/entity/player/Player;"))
    private static Player gb$p7bNearestPlayer(ServerLevel level, double x, double y, double z, double range, boolean noCreative) {
        return LatticeSpawner.nearestPlayer(level, x, y, z, range, noCreative);
    }

    @Redirect(method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;distanceToSqr(DDD)D"))
    private static double gb$p7bPlayerDistance(Player player, double x, double y, double z) {
        return LatticeSpawner.distanceSqr(player, x, y, z);
    }

    @Inject(method = "mobsAt", at = @At("HEAD"), cancellable = true)
    //#if MC >= 26.3
    private static void gb$p7bWorldMobs(ServerLevel level, StructureManager structureManager, ChunkGenerator generator, MobCategory mobCategory, BlockPos pos,
                                        CallbackInfoReturnable<WeightedList<MobSpawnSettings.SpawnerData>> cir) {
        if (!(level instanceof LatticeLevel l)) return;
        ServerLevel world = l.parent();
        cir.setReturnValue(mobsAt(world, world.structureManager(), world.getChunkSource().getGenerator(), mobCategory, Climate.toWorld(l, pos)));
    }
    //#else
    //$$ private static void gb$p7bWorldMobs(ServerLevel level, StructureManager structureManager, ChunkGenerator generator, MobCategory mobCategory, BlockPos pos,
    //$$                                     Holder<Biome> biome,
    //$$                                     CallbackInfoReturnable<WeightedList<MobSpawnSettings.SpawnerData>> cir) {
    //$$     if (!(level instanceof LatticeLevel l)) return;
    //$$     ServerLevel world = l.parent();
    //$$     // the world's biome at the mapped spot, as 26.3 reads it
    //$$     cir.setReturnValue(mobsAt(world, world.structureManager(), world.getChunkSource().getGenerator(), mobCategory, Climate.toWorld(l, pos), null));
    //$$ }
    //#endif

    /** A mob whose home is a lattice counts against that lattice's cap, not the world's. */
    @Redirect(method = "createState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;isPersistenceRequired()Z"))
    private static boolean gb$p7bLatticeMobs(Mob mob) {
        return mob.isPersistenceRequired() || Exporter.home(mob) != 0;
    }
}
