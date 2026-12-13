package gulliverblocks.lattice;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.debug.SelfTest;
import gulliverblocks.lattice.octree.LatticeOctree;
import gulliverblocks.mixin.MinecraftServerAccessor;
import gulliverblocks.platform.Services;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Creating, registering and finding lattice levels (DESIGN.md 5.1, 17).
 *
 * A lattice level is registered in the server's level map, right after its
 * world dimension, so vanilla ticks, saves and closes it with everything
 * else. Its id is {@code lilliput_unbound:lattice/<ns>/<path>/<k>}; it is
 * never offered as a dimension (levelKeys and the dimension argument skip
 * it). Levels created while the server iterates its levels are registered
 * at the end of that tick; until then they already work, they just aren't
 * ticked or saved by the server loop.
 */
public final class LatticeLevels {
    private static @Nullable MinecraftServer server;
    private static final List<LatticeLevel> PENDING = new ArrayList<>();
    private static boolean inTick;

    private LatticeLevels() {}

    public static boolean isLattice(Level level) {
        return level instanceof LatticeLevel;
    }

    public static boolean isLatticeKey(ResourceKey<Level> key) {
        return key.identifier().getNamespace().equals(GulliverBlocks.MOD_ID) && key.identifier().getPath().startsWith("lattice/");
    }

    /** Id of a coarse lattice level. */
    public static ResourceKey<Level> key(ResourceKey<Level> parent, int k) {
        Identifier p = parent.identifier();
        return ResourceKey.create(Registries.DIMENSION, GulliverBlocks.id("lattice/" + p.getNamespace() + "/" + p.getPath() + "/" + k));
    }

    /** Id of one tile of a fine lattice (DESIGN.md 5.3). */
    public static ResourceKey<Level> key(ResourceKey<Level> parent, int k, int tileX, int tileZ) {
        return key(parent, k, tileX, tileZ, -1);
    }

    /** Id of one tile of a fine lattice, of one of its pages when {@code page >= 0} (D102). */
    public static ResourceKey<Level> key(ResourceKey<Level> parent, int k, int tileX, int tileZ, int page) {
        if (k > 0) return key(parent, k);
        Identifier p = parent.identifier();
        return ResourceKey.create(Registries.DIMENSION, GulliverBlocks.id(
                LatticePages.levelPath(p.getNamespace(), p.getPath(), k, tileX, tileZ, page)));
    }

    // ------------------------------------------------------------------ server lifecycle (mixins)

    /** MinecraftServer.createLevels, after vanilla made its levels: recreate every saved lattice level. */
    public static void onLevelsCreated(MinecraftServer s) {
        server = s;
        PENDING.clear();
        inTick = false;
        LatticeWorld.clearAll();
        MinecraftServerAccessor acc = (MinecraftServerAccessor) s;
        Path root = acc.gb$storageSource().getDimensionPath(ResourceKey.create(Registries.DIMENSION, GulliverBlocks.id("lattice")));
        if (!Files.isDirectory(root)) return;
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root, 7)) {
            files = walk.filter(p -> p.getFileName().toString().equals(LatticeIndex.FILE)).sorted().toList();
        } catch (IOException e) {
            GulliverBlocks.LOGGER.error("Couldn't scan saved lattices in {}", root, e);
            return;
        }
        int loaded = 0;
        for (Path file : files) {
            LatticeIndex index = LatticeIndex.load(file);
            if (index == null) continue;
            ServerLevel parent = s.getLevel(index.parent());
            if (parent == null) {
                GulliverBlocks.LOGGER.warn("Lattice data in {} belongs to the missing dimension {}; kept on disk, not loaded", file, index.parent().identifier());
                continue;
            }
            LatticeWorld world = LatticeWorld.of(parent);
            int k = index.geometry().lattice();
            if (k < world.minLattice() || k > world.maxLattice()) {
                GulliverBlocks.LOGGER.warn("Lattice {} of {} is outside the enabled range {}..{}; kept on disk, not loaded",
                        k, parent.dimension().identifier(), world.minLattice(), world.maxLattice());
                continue;
            }
            world.adopt(create(parent, index));
            loaded++;
        }
        flush();
        GulliverBlocks.LOGGER.info("Loaded {} saved lattice level(s)", loaded);
    }

    /** MinecraftServer.tickChildren HEAD. */
    public static void onTickStart() {
        flush();
        gulliverblocks.migrate.Migration.tick(); // P8: 1.x content of chunks loaded between ticks
        inTick = true;
    }

    /** MinecraftServer.tickChildren TAIL: the levels aren't being iterated now. */
    public static void onTickEnd(MinecraftServer s) {
        inTick = false;
        flush();
        gulliverblocks.migrate.Migration.tick(); // P8: 1.x content of chunks loaded this tick
        for (LatticeWorld w : LatticeWorld.all()) w.endOfTick();
        gulliverblocks.life.LatticeSpawner.tick(s); // P7: natural spawning per lattice
        SelfTest.onTickEnd(s);
        //#if MC >= 26.3
        gulliverblocks.debug.TestPark.onTickEnd(s); // round 9: the owner's survival test park (scripts/testpark.sh, 26.3 only)
        gulliverblocks.debug.ShowcaseWorld.onTickEnd(s); // round 12: the owner's showcase world (scripts/showcase-world.sh, 26.3 only)
        //#endif
        flush();
    }

    /** MinecraftServer.stopServer HEAD. */
    public static void onServerStopping() {
        inTick = false;
        flush();
        gulliverblocks.migrate.Migration.tick(); // P8: nothing queued may miss the final save
    }

    /** After the server stopped (levels saved and closed). */
    public static void onServerStopped() {
        PENDING.clear();
        LatticeWorld.clearAll();
        server = null;
    }

    // ------------------------------------------------------------------ creation

    static LatticeLevel create(ServerLevel parent, LatticeIndex index) {
        MinecraftServer s = parent.getServer();
        MinecraftServerAccessor acc = (MinecraftServerAccessor) s;
        int k = index.geometry().lattice();
        ResourceKey<Level> key = key(parent.dimension(), k, index.tileX(), index.tileZ(), index.page());
        Holder<Biome> voidBiome = s.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.THE_VOID);
        FlatLevelGeneratorSettings flat = new FlatLevelGeneratorSettings(Optional.of(HolderSet.empty()), voidBiome, List.of());
        LevelStem stem = new LevelStem(Holder.direct(index.geometry().dimensionType(parent.dimensionType())), new FlatLevelSource(flat));
        LatticeLevel level = new LatticeLevel(s, acc.gb$executor(), acc.gb$storageSource(), parent, key, stem, index);
        PENDING.add(level);
        if (!inTick) flush();
        Services.platform().fireLevelLoad(s, level);
        GulliverBlocks.LOGGER.info("Lattice level {} ({} of {}), y {}..{}, offset {}", key.identifier(),
                LatticeOctree.scaleName(k), parent.dimension().identifier(), index.geometry().minY(),
                index.geometry().minY() + index.geometry().height(), index.geometry().yOffset());
        return level;
    }

    /** Puts pending lattice levels into the server's level map, each right after its world. */
    private static void flush() {
        if (PENDING.isEmpty() || server == null) return;
        Map<ResourceKey<Level>, ServerLevel> levels = ((MinecraftServerAccessor) server).gb$levels();
        List<LatticeLevel> added = List.copyOf(PENDING);
        PENDING.clear();
        Map<ResourceKey<Level>, ServerLevel> before = new LinkedHashMap<>(levels);
        for (LatticeLevel l : added) before.put(l.dimension(), l);
        List<LatticeLevel> lattices = new ArrayList<>();
        for (ServerLevel l : before.values()) if (l instanceof LatticeLevel ll) lattices.add(ll);
        lattices.sort(java.util.Comparator.comparingInt(LatticeLevel::lattice).thenComparingInt(LatticeLevel::tileX)
                .thenComparingInt(LatticeLevel::tileZ).thenComparingInt(LatticeLevel::page));
        levels.clear();
        for (ServerLevel l : before.values()) {
            if (l instanceof LatticeLevel) continue;
            levels.put(l.dimension(), l);
            for (LatticeLevel ll : lattices) if (ll.parent() == l) levels.put(ll.dimension(), ll);
        }
        for (ServerLevel l : before.values()) levels.putIfAbsent(l.dimension(), l);
        //#if (NEOFORGE || FORGE) && MC < 26.3
        //$$ // NeoForge before 26.3 (and Forge) ticks a cached copy of the level map, renewed only when told (D413)
        //$$ server.markWorldsDirty();
        //#elif FORGE
        //$$ server.markWorldsDirty(); // Forge ticks a cached copy of the level map on every version (D413)
        //#endif
    }
}
