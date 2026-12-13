//#if MC >= 1.20.5
package gulliverblocks.mixin.family;

import gulliverblocks.family.Watchers;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.trialspawner.PlayerDetector;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.UUID;

/** A trial spawner of a lattice detects the world's players around it, in its own blocks (D351). */
@Mixin(TrialSpawnerStateData.class)
public abstract class MixinTrialSpawnerWatchR6B {
    @Redirect(method = "tryDetectPlayers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/trialspawner/PlayerDetector;detect(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/block/entity/trialspawner/PlayerDetector$EntitySelector;Lnet/minecraft/core/BlockPos;DZ)Ljava/util/List;"))
    private List<UUID> gb$r6bDetect(PlayerDetector detector, ServerLevel level, PlayerDetector.EntitySelector selector, BlockPos pos, double range,
                                    boolean lineOfSight) {
        if (level instanceof LatticeLevel l) return Watchers.detect(detector, l, selector, pos, range, lineOfSight);
        return detector.detect(level, selector, pos, range, lineOfSight);
    }
}
//#endif
