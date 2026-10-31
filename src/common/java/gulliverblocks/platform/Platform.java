package gulliverblocks.platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.nio.file.Path;

/** The few things common code needs from the mod loader; each loader supplies one. */
public interface Platform {
    /** "Fabric" or "NeoForge". */
    String loaderName();

    Path configDir();

    boolean isModLoaded(String modId);

    /** Fires the loader's level-load event for a level created at runtime (a lattice level). */
    void fireLevelLoad(MinecraftServer server, ServerLevel level);
}
