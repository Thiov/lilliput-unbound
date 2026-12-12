package gulliverblocks.mixin;

import gulliverblocks.frame.Surfaces;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A body landing on scaled content kicks up the block it lands on, not the marker standing for it (D329). Only the particle: fallOn stays the marker's. */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityLandingR6 {
    //#if NEOFORGE && MC >= 1.21.2
    @ModifyArg(method = "checkFallDamage", at = @At(value = "INVOKE",
            // loader patch: NeoForge's particle carries the block position
            target = "Lnet/minecraft/core/particles/BlockParticleOption;<init>(Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V"),
            index = 1)
    //#else
    //$$ @ModifyArg(method = "checkFallDamage", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/core/particles/BlockParticleOption;<init>(Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/world/level/block/state/BlockState;)V"),
    //$$         index = 1)
    //#endif
    private BlockState gb$r6LandingSurface(BlockState state) {
        LivingEntity self = (LivingEntity) (Object) this;
        return Surfaces.surface(self.level(), self.getOnPosLegacy(), state);
    }
}
