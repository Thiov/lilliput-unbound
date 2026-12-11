package gulliverblocks.mixin;

import gulliverblocks.matter.Hanging;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A leash knot of a lattice sits on its lattice fence (D342): its box from the lattice block position, mapped to the world. */
@Mixin(LeashFenceKnotEntity.class)
public abstract class MixinLeashKnotR6E {
    @Inject(method = "recalculateBoundingBox", at = @At("RETURN"))
    private void gb$r6eKnotToWorld(CallbackInfo ci) {
        Hanging.toWorld((Entity) (Object) this);
    }
}
