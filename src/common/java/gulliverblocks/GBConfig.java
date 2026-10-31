package gulliverblocks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gulliverblocks.platform.Services;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/gulliver_blocks.json. Read once at start; a missing or broken file
 * gives the defaults (and is rewritten with them).
 */
public final class GBConfig {
    /** Finest lattice that can hold blocks: -3 is 1/8 (1/16 and 1/32 need paged lattices, DESIGN.md 5.3). */
    public int minLattice = -3;
    /** Coarsest lattice that can hold blocks: 3 is 8x (up to 5 = 32x). */
    public int maxLattice = 3;
    /** Coarse air cells that fine content may split per server tick to make room (fluids flowing out, DESIGN.md 6.5). */
    public int splitsPerTick = 4096;

    public static GBConfig INSTANCE = new GBConfig();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static void load() {
        Path file = Services.platform().configDir().resolve("gulliver_blocks.json");
        GBConfig cfg = null;
        try {
            if (Files.exists(file)) cfg = GSON.fromJson(Files.readString(file), GBConfig.class);
        } catch (Exception e) {
            GulliverBlocks.LOGGER.warn("Unreadable {}, using defaults: {}", file, e.toString());
        }
        if (cfg == null) cfg = new GBConfig();
        cfg.minLattice = Math.max(-5, Math.min(-1, cfg.minLattice));
        cfg.maxLattice = Math.max(1, Math.min(5, cfg.maxLattice));
        cfg.splitsPerTick = Math.max(0, cfg.splitsPerTick);
        INSTANCE = cfg;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(cfg));
        } catch (IOException e) {
            GulliverBlocks.LOGGER.warn("Couldn't write {}: {}", file, e.toString());
        }
    }
}
