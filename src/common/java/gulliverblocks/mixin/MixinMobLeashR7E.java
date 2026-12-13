//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.matter.Leads;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A mob's leash remembers the scale of its lead (round 7, D377). */
@Mixin(Mob.class)
public abstract class MixinMobLeashR7E {
    @Inject(method = "setLeashData", at = @At("HEAD"))
    private void gb$r7eLeadScale(Leashable.LeashData next, CallbackInfo ci) {
        Leads.onLeashData((Mob) (Object) this, next);
    }
}
//#endif
