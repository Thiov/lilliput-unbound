package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeEffects;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Vanilla's positional broadcasts (sounds, level events, block events) see a framed player in its frame's world
 * at its real position (D326): the world's effects of its framed action reach it, and the lattice dimension's
 * broadcasts, which lattice levels forward themselves, no longer reach it at lattice coordinates.
 */
@Mixin(PlayerList.class)
public abstract class MixinPlayerListBroadcastR6 {
    @Shadow
    @Final
    private List<ServerPlayer> players;

    @Inject(method = "broadcast", at = @At("HEAD"), cancellable = true)
    private void gb$r6FramedListeners(@Nullable Player except, double x, double y, double z, double range, ResourceKey<Level> dimension,
                                      Packet<?> packet, CallbackInfo ci) {
        if (LatticeEffects.broadcast(this.players, except, x, y, z, range, dimension, packet)) ci.cancel();
    }
}
