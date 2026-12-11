package gulliverblocks.mixin.family;

import gulliverblocks.family.Targets;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Thunder finds lightning rods of the lattices too, each within 128 blocks of its own lattice (D369). */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelRodR7B {
    @Inject(method = "findLightningRod", at = @At("RETURN"), cancellable = true)
    private void gb$r7bLatticeRod(BlockPos center, CallbackInfoReturnable<Optional<BlockPos>> cir) {
        Optional<BlockPos> rod = Targets.lightningRod((ServerLevel) (Object) this, center, cir.getReturnValue());
        if (rod != null) cir.setReturnValue(rod);
    }
}
