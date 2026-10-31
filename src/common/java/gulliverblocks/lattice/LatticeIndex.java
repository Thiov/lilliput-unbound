package gulliverblocks.lattice;

import gulliverblocks.GulliverBlocks;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The lattice level's {@code lattice.dat} (DESIGN.md 5.1, 20 D17): which
 * world dimension and lattice it belongs to, its geometry, and the set of
 * its chunks that hold data. Only chunks in the set are ever loaded on
 * behalf of the world, and a read of any other chunk is answered with air
 * without touching it.
 */
public final class LatticeIndex {
    public static final String FILE = "lattice.dat";
    private static final int VERSION = 2;

    private final ResourceKey<Level> parent;
    private final LatticeGeometry geometry;
    private final int tileX, tileZ;
    /** Vertical page of a lattice taller than a level (DESIGN.md 5.3, D100), -1 when unpaged. */
    private final int page;
    private final LongSet chunks = new LongOpenHashSet();
    private boolean dirty;

    public LatticeIndex(ResourceKey<Level> parent, LatticeGeometry geometry, int tileX, int tileZ) {
        this(parent, geometry, tileX, tileZ, -1);
    }

    public LatticeIndex(ResourceKey<Level> parent, LatticeGeometry geometry, int tileX, int tileZ, int page) {
        this.parent = parent;
        this.geometry = geometry;
        this.tileX = tileX;
        this.tileZ = tileZ;
        this.page = page;
        this.dirty = true;
    }

    /** Tile of a fine lattice (DESIGN.md 5.3); 0, 0 for coarse lattices. */
    public int tileX() {
        return tileX;
    }

    public int tileZ() {
        return tileZ;
    }

    /** Page of a paged lattice (D100), -1 for every lattice that fits one level. */
    public int page() {
        return page;
    }

    public ResourceKey<Level> parent() {
        return parent;
    }

    public LatticeGeometry geometry() {
        return geometry;
    }

    public boolean has(int chunkX, int chunkZ) {
        return chunks.contains(ChunkPos.pack(chunkX, chunkZ));
    }

    /** @return true when the chunk is new to the index */
    public boolean mark(int chunkX, int chunkZ) {
        if (!chunks.add(ChunkPos.pack(chunkX, chunkZ))) return false;
        dirty = true;
        return true;
    }

    public LongSet chunks() {
        return chunks;
    }

    public int size() {
        return chunks.size();
    }

    public void save(Path dimensionDir) {
        if (!dirty) return;
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putString("parent", parent.identifier().toString());
        tag.put("geometry", geometry.save());
        tag.putInt("tile_x", tileX);
        tag.putInt("tile_z", tileZ);
        if (page >= 0) tag.putInt("page", page);
        tag.putLongArray("chunks", chunks.toLongArray());
        try {
            Files.createDirectories(dimensionDir);
            Path tmp = dimensionDir.resolve(FILE + ".tmp");
            NbtIo.writeCompressed(tag, tmp);
            Files.move(tmp, dimensionDir.resolve(FILE), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            dirty = false;
        } catch (IOException e) {
            GulliverBlocks.LOGGER.error("Couldn't save lattice index in {}", dimensionDir, e);
        }
    }

    public static @Nullable LatticeIndex load(Path file) {
        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            Identifier parentId = Identifier.tryParse(tag.getStringOr("parent", ""));
            if (parentId == null) return null;
            LatticeGeometry geometry = LatticeGeometry.load(tag.getCompoundOrEmpty("geometry"));
            if (tag.getIntOr("version", 0) < 2 && geometry.lattice() < 0) {
                GulliverBlocks.LOGGER.warn("Skipping pre-tile fine lattice data in {} (development worlds only)", file);
                return null;
            }
            LatticeIndex index = new LatticeIndex(ResourceKey.create(Registries.DIMENSION, parentId), geometry,
                    tag.getIntOr("tile_x", 0), tag.getIntOr("tile_z", 0), tag.getIntOr("page", -1));
            for (long c : tag.getLongArray("chunks").orElse(new long[0])) index.chunks.add(c);
            index.dirty = false;
            return index;
        } catch (IOException | RuntimeException e) {
            GulliverBlocks.LOGGER.error("Unreadable lattice index {}", file, e);
            return null;
        }
    }
}
