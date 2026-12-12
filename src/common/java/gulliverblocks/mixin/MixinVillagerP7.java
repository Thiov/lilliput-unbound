package gulliverblocks.mixin;

import gulliverblocks.life.FrameBehaviors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.SpawnUtil;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Optional;

/**
 * The golem a framed villager's village calls for is spawned in the
 * villager's frame (P7, D138): vanilla looks for a place around the villager
 * in lattice k's level, 10 frame blocks around it, and the golem is exported
 * to the world with the lattice's size (DESIGN.md 8.1).
 */
@Mixin(Villager.class)
public abstract class MixinVillagerP7 {
    //#if MC >= 1.21.2
    @Redirect(method = "spawnGolemIfNeeded", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/SpawnUtil;trySpawnMob(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;IIILnet/minecraft/util/SpawnUtil$Strategy;Z)Ljava/util/Optional;"))
    private <T extends Mob> Optional<T> gb$p7bGolemInFrame(EntityType<T> type, EntitySpawnReason reason, ServerLevel level, BlockPos start, int attempts,
                                                           int rangeXZ, int rangeY, SpawnUtil.Strategy strategy, boolean checkCollisions) {
        Villager self = (Villager) (Object) this;
        if (!FrameBehaviors.framedBody(level, self)) return SpawnUtil.trySpawnMob(type, reason, level, start, attempts, rangeXZ, rangeY, strategy, checkCollisions);
        return FrameBehaviors.inFrame(level, self,
                l -> SpawnUtil.trySpawnMob(type, reason, l, l == level ? start : self.blockPosition(), attempts, rangeXZ, rangeY, strategy, checkCollisions));
    }
    //#else
    //$$ @Redirect(method = "spawnGolemIfNeeded", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/util/SpawnUtil;trySpawnMob(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;IIILnet/minecraft/util/SpawnUtil$Strategy;)Ljava/util/Optional;"))
    //$$ private <T extends Mob> Optional<T> gb$p7bGolemInFrame(EntityType<T> type, EntitySpawnReason reason, ServerLevel level, BlockPos start, int attempts,
    //$$                                                        int rangeXZ, int rangeY, SpawnUtil.Strategy strategy) {
    //$$     Villager self = (Villager) (Object) this;
    //$$     if (!FrameBehaviors.framedBody(level, self)) return SpawnUtil.trySpawnMob(type, reason, level, start, attempts, rangeXZ, rangeY, strategy);
    //$$     return FrameBehaviors.inFrame(level, self,
    //$$             l -> SpawnUtil.trySpawnMob(type, reason, l, l == level ? start : self.blockPosition(), attempts, rangeXZ, rangeY, strategy));
    //$$ }
    //#endif
}
