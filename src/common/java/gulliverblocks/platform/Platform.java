package gulliverblocks.platform;

import gulliverblocks.network.GBPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

/** The few things common code needs from the mod loader; each loader supplies one. */
public interface Platform {
    /** "Fabric" or "NeoForge". */
    String loaderName();

    Path configDir();

    boolean isModLoaded(String modId);

    /** Fires the loader's level-load event for a level created at runtime (a lattice level). */
    void fireLevelLoad(MinecraftServer server, ServerLevel level);

    /** Sends a packet to one player; does nothing when the player's client lacks Lilliput Unbound' channel. */
    void sendToPlayer(ServerPlayer player, GBPayload payload);

    /** Whether the player's client takes this packet (R6 entities: a payload put into a vanilla bundle, D343). */
    boolean canSend(ServerPlayer player, GBPayload payload);
}
