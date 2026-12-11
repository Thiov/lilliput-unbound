package gulliverblocks.mixin.family;

import gulliverblocks.family.Targets;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A bolt striking a lattice lightning rod lights its fire and cleans copper at the rod's lattice (D387). */
@Mixin(LightningBolt.class)
public abstract class MixinLightningBoltLatticeR8B {
    @Shadow
    private boolean visualOnly;

    @Inject(method = "spawnFire", at = @At("HEAD"), cancellable = true)
    private void gb$r8bLatticeFire(int additionalSources, CallbackInfo ci) {
        if (!visualOnly && Targets.fire((LightningBolt) (Object) this, additionalSources)) ci.cancel();
    }

    @Inject(method = "clearCopperOnLightningStrike", at = @At("HEAD"), cancellable = true)
    private static void gb$r8bLatticeCopper(Level level, BlockPos struckPos, CallbackInfo ci) {
        LatticeWorld.At rod = Targets.rodAt(level, struckPos);
        if (rod == null) return;
        ci.cancel();
        LightningBoltInvokerR8B.gb$r8bClearCopper(rod.level(), rod.pos());
    }
}
