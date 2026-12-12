package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ConduitBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * A lattice conduit gives conduit power to the world's players in its range and attacks the world's enemies near it,
 * distances in its own blocks; every size (D352). The hit lands in the target's world (LivingEntity hurt rule, D352).
 */
@Mixin(ConduitBlockEntity.class)
public abstract class MixinConduitSightR6B {
    @Inject(method = "applyEffects", at = @At("HEAD"))
    private static void gb$r6bLook(Level level, BlockPos pos, List<BlockPos> effectBlocks, CallbackInfo ci) {
        Sight.open(level, Sight.ANY);
    }

    @Inject(method = "applyEffects", at = @At("RETURN"))
    private static void gb$r6bDone(Level level, BlockPos pos, List<BlockPos> effectBlocks, CallbackInfo ci) {
        Sight.close(level);
    }

    @Redirect(method = "applyEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos gb$r6bPlayerAt(Player p) {
        return Sight.blockPosition(p);
    }

    //#if MC >= 1.21.2
    @Inject(method = "updateAndAttackTarget", at = @At("HEAD"))
    private static void gb$r6bHunt(ServerLevel level, BlockPos pos, BlockState state, ConduitBlockEntity entity, boolean active, CallbackInfo ci) {
        Sight.open(level, Sight.ANY);
    }

    @Inject(method = "updateAndAttackTarget", at = @At("RETURN"))
    private static void gb$r6bHunted(ServerLevel level, BlockPos pos, BlockState state, ConduitBlockEntity entity, boolean active, CallbackInfo ci) {
        Sight.close(level);
    }
    //#else
    //$$ // before 1.21.2 the hunt and its attack are updateDestroyTarget's
    //$$ @Inject(method = "updateDestroyTarget", at = @At("HEAD"))
    //$$ private static void gb$r6bHunt(Level level, BlockPos pos, BlockState state, List<BlockPos> effectBlocks, ConduitBlockEntity entity, CallbackInfo ci) {
    //$$     Sight.open(level, Sight.ANY);
    //$$ }
    //$$
    //$$ @Inject(method = "updateDestroyTarget", at = @At("RETURN"))
    //$$ private static void gb$r6bHunted(Level level, BlockPos pos, BlockState state, List<BlockPos> effectBlocks, ConduitBlockEntity entity, CallbackInfo ci) {
    //$$     Sight.close(level);
    //$$ }
    //#endif

    @Redirect(method = "updateDestroyTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos gb$r6bTargetAt(LivingEntity e) {
        return Sight.blockPosition(e);
    }
}
