package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BaseSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A lattice spawner counts the world's mobs of its kind within its own spawn range before it adds more (D351, D352):
 * its mobs live in the world, and its cap of 6 found none.
 */
@Mixin(BaseSpawner.class)
public abstract class MixinSpawnerSightR6B {
    @Inject(method = "serverTick", at = @At("HEAD"))
    private void gb$r6bLook(ServerLevel level, BlockPos pos, CallbackInfo ci) {
        Sight.open(level, Sight.ANY);
    }

    @Inject(method = "serverTick", at = @At("RETURN"))
    private void gb$r6bDone(ServerLevel level, BlockPos pos, CallbackInfo ci) {
        Sight.close(level);
    }
}
