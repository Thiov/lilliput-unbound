//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.matter.ItemUse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bucket aiming inside the frame of its lattice reaches in frame blocks (matter/ItemUse, D152). */
@Mixin(Player.class)
public abstract class MixinPlayerReachR3 {
    @Inject(method = "blockInteractionRange", at = @At("RETURN"), cancellable = true)
    private void gb$r3mReach(CallbackInfoReturnable<Double> cir) {
        double range = cir.getReturnValueD();
        double framed = ItemUse.reach((Player) (Object) this, range);
        if (framed != range) cir.setReturnValue(framed);
    }
}
//#endif
