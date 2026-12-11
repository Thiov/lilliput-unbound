package gulliverblocks.mixin;

import gulliverblocks.hands.LatticeScreens;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** A lattice sign's editor is found in the lattice's world and measured in frame units, on both sides (D321). */
@Mixin(SignBlockEntity.class)
public abstract class MixinSignEditR6 {
    @Inject(method = "playerIsTooFarAwayToEdit", at = @At("HEAD"), cancellable = true)
    private void gb$r6LatticeEditor(UUID player, CallbackInfoReturnable<Boolean> cir) {
        SignBlockEntity self = (SignBlockEntity) (Object) this;
        if (self.getLevel() == null) return;
        Boolean far = LatticeScreens.tooFarToEdit(self.getLevel(), self.getBlockPos(), player);
        if (far != null) cir.setReturnValue(far);
    }
}
