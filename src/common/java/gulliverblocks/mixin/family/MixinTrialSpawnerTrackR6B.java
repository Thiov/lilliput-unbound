//#if MC >= 1.20.5
package gulliverblocks.mixin.family;

import gulliverblocks.family.Watchers;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** A lattice trial spawner keeps tracking its mobs in the world (D351): same UUID, distance in its own blocks. */
@Mixin(TrialSpawner.class)
public abstract class MixinTrialSpawnerTrackR6B {
    @Inject(method = "shouldMobBeUntracked", at = @At("HEAD"), cancellable = true)
    private static void gb$r6bUntracked(ServerLevel level, BlockPos pos, UUID id, CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof LatticeLevel l) cir.setReturnValue(Watchers.untracked(l, pos, id));
    }
}
//#endif
