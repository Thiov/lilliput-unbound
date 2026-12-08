package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fire lights a portal frame in a lattice of the Overworld or the Nether
 * (DESIGN.md 8.6; P3 rest, D143): a lattice level has its own dimension
 * key, so vanilla's check would never let a lattice portal form.
 */
@Mixin(BaseFireBlock.class)
public abstract class MixinBaseFireBlockLattice {
    @Inject(method = "inPortalDimension", at = @At("HEAD"), cancellable = true)
    private static void gb$p3cPortalDimension(Level level, CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof LatticeLevel l)
            cir.setReturnValue(l.parent().dimension() == Level.OVERWORLD || l.parent().dimension() == Level.NETHER);
    }
}
