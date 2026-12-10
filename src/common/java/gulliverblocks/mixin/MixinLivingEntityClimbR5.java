package gulliverblocks.mixin;

import gulliverblocks.api.Bodies;
import gulliverblocks.seam.Seams;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Climbing scaled ladders, vines and scaffolding (D286, owner, play-test 4): a body that moves by Gulliver's
 * rules (players since D270) stands in world cells, where a 1/8 ladder is only a split marker. The block it
 * climbs is the real block at its feet, looked for through split markers down to its own lattice, so a tiny
 * climbs a 1/8 ladder and a normal player doesn't climb tiny ones. Same on both sides (client: client
 * lattice levels), so the client predicts what the server does.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityClimbR5 {
    @Redirect(method = "onClimbable", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getInBlockState()Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r5ClimbState(LivingEntity self) {
        BlockState state = self.getInBlockState();
        if (!gulliverblocks.block.LatticeMarkerBlock.is(state) || self.level() instanceof gulliverblocks.lattice.LatticeLevel) return state;
        int finest = Bodies.latticeFor(Bodies.size(self));
        if (finest >= 0) return state;
        return Seams.fineStateAt(self.level(), self.getX(), self.getY() + 1.0E-4D, self.getZ(), finest);
    }
}
