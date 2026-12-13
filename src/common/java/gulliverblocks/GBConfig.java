package gulliverblocks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import gulliverblocks.platform.Services;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * config/lilliput_unbound.json. Read once at start; a missing or broken file
 * gives the defaults (and is rewritten with them). The config screen
 * (client/GBConfigScreen) edits a copy and {@link #apply applies} it.
 *
 * Every value is listed once in {@link #OPTIONS} with its range: the file
 * is clamped by it and the screen is built from it.
 */
public final class GBConfig {
    /** Finest lattice that can hold blocks: -3 is 1/8 (1/16 and 1/32 are paged lattices, DESIGN.md 5.3). */
    public int minLattice = -3;
    /** Coarsest lattice that can hold blocks: 3 is 8x (up to 5 = 32x). */
    public int maxLattice = 3;
    /** Coarse air cells that fine content may split per server tick to make room (fluids flowing out, DESIGN.md 6.5, 19). */
    public int splitsPerTick = 4096;
    /** Lattice chunks sent to one player per tick, nearest first (the network cap of DESIGN.md 19). */
    public int latticeChunksPerTick = 24;
    /**
     * Milliseconds per tick one lattice of a dimension may spend on random
     * ticks; beyond it the rest of that tick's random ticks are skipped
     * (never block or fluid ticks; DESIGN.md 19). 0 = no limit.
     */
    public int randomTickBudgetMs = 10;
    /** Natural spawning inside lattices (1/8 monsters in 1/8 caves, DESIGN.md 7.6). */
    public boolean latticeSpawning = true;
    /**
     * World cells of one world chunk that may be split into finer cells (the memory budget of DESIGN.md 19).
     * Once a chunk holds this many, fine content can only go into cells that are split already.
     */
    public int maxSplitCellsPerChunk = 4096;
    /**
     * Lattice chunk data sent to one player, in KB per second (the bandwidth cap of DESIGN.md 19): beyond it
     * the farthest chunks wait. Block changes inside chunks a player already has are never held back.
     */
    public int latticeBandwidthKB = 256;
    /**
     * Client: how far, in world chunks, lattices finer than the world are drawn (DESIGN.md 19). At or above
     * the game's own render distance this limits nothing.
     */
    public int latticeRenderDistance = 32;
    /** Client: the scale badge in the lower-left corner of item slots (DESIGN.md 10.1; round 5, D262). */
    public boolean scaleBadges = true;
    /**
     * Server: players resized by Gulliver move in their lattice's frame (vanilla physics at their scale, R5 frames)
     * instead of by Gulliver's own movement rules. Off by default (owner, play-test 2, D270): Gulliver's tiny and
     * giant movement is part of the game; collision with scaled blocks is exact either way (D242).
     */
    public boolean framePlayers = false;
    /**
     * Mods that never see lattice levels when they ask the server for all its levels (DESIGN.md 17): mod ids,
     * or class name prefixes (anything with a dot, e.g. "xaero."). See compat/LevelLists.
     */
    public List<String> latticeLevelsDeny = new ArrayList<>();
    /** Exceptions to {@link #latticeLevelsDeny} and to the built-in list: these do see lattice levels. */
    public List<String> latticeLevelsAllow = new ArrayList<>();

    /** The values in force. */
    public static GBConfig INSTANCE = new GBConfig();
    /** The values in the file: {@link #INSTANCE}, except for an edited lattice range that waits for the next start. */
    public static GBConfig SAVED = INSTANCE;

    /** One value: its json name (also its lang key suffix), range, and whether a change needs the world reloaded. */
    public record Option(String key, int min, int max, int step, int fallback, boolean toggle, boolean restart,
                         ToIntFunction<GBConfig> get, Setter set) {
        public int clamp(int v) {
            return Math.max(min, Math.min(max, v));
        }

        /** Number of positions a slider over this option has. */
        public int stops() {
            return (max - min) / step + 1;
        }

        /** The value at a slider position 0..stops-1. */
        public int at(int stop) {
            return clamp(min + Math.max(0, Math.min(stops() - 1, stop)) * step);
        }

        /** The slider position nearest to a value. */
        public int stopOf(int value) {
            return Math.max(0, Math.min(stops() - 1, Math.round((clamp(value) - min) / (float) step)));
        }
    }

    @FunctionalInterface
    public interface Setter {
        void set(GBConfig config, int value);
    }

    public static final List<Option> OPTIONS = List.of(
            new Option("minLattice", -5, -1, 1, -3, false, true, c -> c.minLattice, (c, v) -> c.minLattice = v),
            new Option("maxLattice", 1, 5, 1, 3, false, true, c -> c.maxLattice, (c, v) -> c.maxLattice = v),
            new Option("splitsPerTick", 0, 65536, 256, 4096, false, false, c -> c.splitsPerTick, (c, v) -> c.splitsPerTick = v),
            new Option("latticeChunksPerTick", 1, 256, 1, 24, false, false, c -> c.latticeChunksPerTick, (c, v) -> c.latticeChunksPerTick = v),
            new Option("randomTickBudgetMs", 0, 50, 1, 10, false, false, c -> c.randomTickBudgetMs, (c, v) -> c.randomTickBudgetMs = v),
            new Option("latticeSpawning", 0, 1, 1, 1, true, false, c -> c.latticeSpawning ? 1 : 0, (c, v) -> c.latticeSpawning = v != 0),
            new Option("maxSplitCellsPerChunk", 256, 98304, 256, 4096, false, false, c -> c.maxSplitCellsPerChunk, (c, v) -> c.maxSplitCellsPerChunk = v),
            new Option("latticeBandwidthKB", 16, 4096, 16, 256, false, false, c -> c.latticeBandwidthKB, (c, v) -> c.latticeBandwidthKB = v),
            new Option("latticeRenderDistance", 2, 32, 1, 32, false, false, c -> c.latticeRenderDistance, (c, v) -> c.latticeRenderDistance = v),
            new Option("scaleBadges", 0, 1, 1, 1, true, false, c -> c.scaleBadges ? 1 : 0, (c, v) -> c.scaleBadges = v != 0),
            new Option("framePlayers", 0, 1, 1, 0, true, true, c -> c.framePlayers ? 1 : 0, (c, v) -> c.framePlayers = v != 0));

    /** The fields that are lists of names: only in the file, not on the settings screen. */
    public static final List<String> LISTS = List.of("latticeLevelsDeny", "latticeLevelsAllow");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Brings every value into its range. */
    public void sanitize() {
        for (Option o : OPTIONS) o.set().set(this, o.clamp(o.get().applyAsInt(this)));
        latticeLevelsDeny = names(latticeLevelsDeny);
        latticeLevelsAllow = names(latticeLevelsAllow);
    }

    /** A list from the file without nulls, blanks and repeats (a missing list is empty). */
    private static List<String> names(List<String> list) {
        List<String> out = new ArrayList<>();
        if (list != null) {
            for (String s : list) {
                if (s == null || s.isBlank()) continue;
                String name = s.trim();
                if (!out.contains(name)) out.add(name);
            }
        }
        return out;
    }

    public GBConfig copy() {
        GBConfig c = new GBConfig();
        for (Option o : OPTIONS) o.set().set(c, o.get().applyAsInt(this));
        c.latticeLevelsDeny = names(latticeLevelsDeny);
        c.latticeLevelsAllow = names(latticeLevelsAllow);
        return c;
    }

    /** Back to the defaults. */
    public void reset() {
        for (Option o : OPTIONS) o.set().set(this, o.fallback());
    }

    /** Whether a value that only takes effect after the world is reloaded differs. */
    public boolean needsRestart(GBConfig other) {
        for (Option o : OPTIONS) if (o.restart() && o.get().applyAsInt(this) != o.get().applyAsInt(other)) return true;
        return false;
    }

    public static Path file() {
        return Services.platform().configDir().resolve("lilliput_unbound.json");
    }

    /** Reads a config file; the defaults when it is missing or broken. Always in range. */
    public static GBConfig read(Path file) {
        GBConfig cfg = null;
        try {
            if (Files.exists(file)) cfg = GSON.fromJson(Files.readString(file), GBConfig.class);
        } catch (Exception e) {
            GulliverBlocks.LOGGER.warn("Unreadable {}, using defaults: {}", file, e.toString());
        }
        if (cfg == null) cfg = new GBConfig();
        cfg.sanitize();
        return cfg;
    }

    public void write(Path file) {
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this));
        } catch (IOException e) {
            GulliverBlocks.LOGGER.warn("Couldn't write {}: {}", file, e.toString());
        }
    }

    static void load() {
        Path file = file();
        INSTANCE = read(file);
        SAVED = INSTANCE;
        INSTANCE.write(file);
        gulliverblocks.compat.LevelLists.reload();
    }

    /**
     * Makes an edited config live and writes the file. The lattice range of
     * a running world stays as it was loaded (lattice levels exist per
     * range); it follows on the next start.
     */
    public static void apply(GBConfig edited) {
        GBConfig saved = edited.copy();
        saved.sanitize();
        GBConfig live = saved.copy();
        for (Option o : OPTIONS) if (o.restart()) o.set().set(live, o.get().applyAsInt(INSTANCE));
        INSTANCE = live;
        SAVED = saved;
        gulliverblocks.compat.LevelLists.reload();
        saved.write(file());
    }
}
