package gulliverblocks.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The listener's floating flag, read by the self-test (P3 gaps): a framed player on world blocks must not count as floating. */
@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerGamePacketListenerAccessor {
    @Accessor("clientIsFloating")
    boolean gb$p3bClientIsFloating();

    /** The id of the teleport the listener waits to have confirmed (P3 rest: the self-test's riders answer it). */
    @Accessor("awaitingTeleport")
    int gb$p3cAwaitingTeleport();
}
