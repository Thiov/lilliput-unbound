//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A rider of a scaled boat sits in it (D343): the seat height comes from the boat's (scaled) dimensions, but the seat's
 * fore-aft offset (0.15 in a chest boat, 0.2 / -0.6 for two riders) is a constant in blocks: scaled with the boat.
 */
@Mixin(AbstractBoat.class)
public abstract class MixinBoatRiderR6E {
    @ModifyArg(method = "getPassengerAttachmentPoint", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;<init>(DDD)V"), index = 2)
    private double gb$r6eSeatOffset(double offset) {
        int k = EntityItems.home((Entity) (Object) this);
        return k == 0 ? offset : Math.scalb(offset, k);
    }
}
//#endif
