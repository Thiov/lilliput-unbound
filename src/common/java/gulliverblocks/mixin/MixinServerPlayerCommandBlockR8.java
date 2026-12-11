package gulliverblocks.mixin;

import gulliverblocks.hands.LatticeScreens;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A lattice command block's data goes to the client lattice level's command block (D395), not to the client's world. */
@Mixin(ServerPlayer.class)
public abstract class MixinServerPlayerCommandBlockR8 {
    @Inject(method = "openCommandBlock", at = @At("HEAD"), cancellable = true)
    private void gb$r8LatticeCommandBlock(CommandBlockEntity be, CallbackInfo ci) {
        if (LatticeScreens.openCommandBlock((ServerPlayer) (Object) this, be)) ci.cancel();
    }
}
