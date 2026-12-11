package gulliverblocks.mixin.family;

import gulliverblocks.family.Targets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A bolt striking a world cell that holds a lattice lightning rod strikes the rod (D369). */
@Mixin(LightningBolt.class)
public abstract class MixinLightningBoltRodR7B {
    @Inject(method = "powerLightningRod", at = @At("HEAD"))
    private void gb$r7bStrikeLatticeRod(CallbackInfo ci) {
        LightningBolt self = (LightningBolt) (Object) this;
        Targets.strike(self.level(), BlockPos.containing(self.getX(), self.getY() - 1.0E-6D, self.getZ()));
    }
}
