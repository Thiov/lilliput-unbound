package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeChunkTracker;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockEventData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Block events in a lattice level (chest lids, note blocks, pistons), level
 * events and breaking progress go to the players who see it (DESIGN.md 15,
 * 6.7, 14.5).
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelTrack {
    @Inject(method = "doBlockEvent", at = @At("RETURN"))
    private void gb$trackLatticeEvent(BlockEventData event, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && (Object) this instanceof LatticeLevel l)
            LatticeChunkTracker.onBlockEvent(l, event.pos(), event.block(), event.paramA(), event.paramB());
    }

    @Inject(method = "levelEvent", at = @At("HEAD"))
    //#if MC >= 1.21.2
    private void gb$trackLatticeLevelEvent(Entity source, int type, BlockPos pos, int data, CallbackInfo ci) {
    //#else
    //$$ private void gb$trackLatticeLevelEvent(net.minecraft.world.entity.player.Player source, int type, BlockPos pos, int data, CallbackInfo ci) {
    //#endif
        if ((Object) this instanceof LatticeLevel l) LatticeChunkTracker.onLevelEvent(l, type, pos, data);
    }

    @Inject(method = "destroyBlockProgress", at = @At("HEAD"))
    private void gb$trackLatticeBreaking(int id, BlockPos pos, int progress, CallbackInfo ci) {
        if ((Object) this instanceof LatticeLevel l) LatticeChunkTracker.onDestroyProgress(l, id, pos, progress);
    }
}
