package gulliverblocks.mixin;

import gulliverblocks.hands.LatticeScreens;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
//#if MC >= 26.3
import net.minecraft.world.level.block.entity.SignTextSlot;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The editor of a lattice sign opens on the client's lattice level (D321); vanilla's packets named a lattice
 * position in the client's world (and its block update put a ghost block there).
 */
@Mixin(ServerPlayer.class)
public abstract class MixinServerPlayerSignR6 {
    @Inject(method = "openTextEdit", at = @At("HEAD"), cancellable = true)
    //#if MC >= 26.3
    private void gb$r6LatticeSign(SignBlockEntity sign, SignTextSlot slot, CallbackInfo ci) {
    //#else
    //$$ private void gb$r6LatticeSign(SignBlockEntity sign, boolean slot, CallbackInfo ci) {
    //#endif
        if (LatticeScreens.openSign((ServerPlayer) (Object) this, sign, slot)) ci.cancel();
    }
}
