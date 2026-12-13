//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.frame.LatticePortals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A nether portal of lattice k leads to a portal of lattice k on the other
 * side (DESIGN.md 8.6; P3 rest, D143). The portal step runs in the world
 * (D114); when the body stood in a portal block of its frame's lattice, the
 * destination is looked for, and made, in the other dimension's lattice k.
 */
@Mixin(NetherPortalBlock.class)
public abstract class MixinNetherPortalLattice {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void gb$p3cLatticeDestination(ServerLevel currentLevel, Entity entity, BlockPos portalEntryPos, CallbackInfoReturnable<TeleportTransition> cir) {
        TeleportTransition t = LatticePortals.destination(currentLevel, entity, portalEntryPos);
        if (t != null) cir.setReturnValue(t);
    }
}
//#endif
