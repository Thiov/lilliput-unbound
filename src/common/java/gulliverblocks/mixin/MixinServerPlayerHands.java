package gulliverblocks.mixin;

import gulliverblocks.hands.Beds;
import gulliverblocks.hands.Hands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hands on the server player (DESIGN.md 9): a held-down mining action on a
 * lattice block advances with the player's tick (D123), and a respawn point
 * in a lattice level is the mapped place in its world (9.5).
 */
@Mixin(ServerPlayer.class)
public abstract class MixinServerPlayerHands {
    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$p4bTickMining(CallbackInfo ci) {
        Hands.tickMining((ServerPlayer) (Object) this);
    }

    //#if MC >= 1.20.5
    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("RETURN"), cancellable = true)
    private void gb$p4bLatticeRespawn(boolean consumeSpawnBlock, TeleportTransition.PostTeleportTransition postTeleportTransition,
                                      CallbackInfoReturnable<TeleportTransition> cir) {
        TeleportTransition t = cir.getReturnValue();
        TeleportTransition mapped = Beds.respawn((ServerPlayer) (Object) this, t);
        if (mapped != t) cir.setReturnValue(mapped);
    }
    //#endif
}
