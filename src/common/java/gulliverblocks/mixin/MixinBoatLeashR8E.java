//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.matter.Leads;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A boat's leash remembers the scale of its lead, as a mob's does (round 8, D393; D377). */
@Mixin(AbstractBoat.class)
public abstract class MixinBoatLeashR8E {
    @Inject(method = "setLeashData", at = @At("HEAD"))
    private void gb$r8eBoatLeadScale(Leashable.LeashData next, CallbackInfo ci) {
        AbstractBoat self = (AbstractBoat) (Object) this;
        Leads.onLeashData(self, self, next);
    }
}
//#endif
