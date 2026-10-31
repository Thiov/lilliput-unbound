package gulliverblocks.lattice;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The level that stores lattice k of one world dimension (DESIGN.md 5).
 * A completely ordinary server level, so vanilla and every mod run in it
 * unchanged; only three things differ: block writes pass the ownership
 * guard, entities are never added (P5 exports them to the world instead),
 * and saving also writes the lattice index.
 */
public final class LatticeLevel extends ServerLevel {
    private final ServerLevel parent;
    private final int lattice;
    private final LatticeGeometry geometry;
    private final LatticeIndex index;
    private final Path dimensionDir;
    final TicketMirror.Mirror mirror = new TicketMirror.Mirror();

    LatticeLevel(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess storage,
                 ServerLevel parent, ResourceKey<Level> key, LevelStem stem, LatticeIndex index) {
        super(server, executor, storage, new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
                key, stem, false, BiomeManager.obfuscateSeed(server.getWorldGenSettings().options().seed()), List.of(), false);
        this.parent = parent;
        this.lattice = index.geometry().lattice();
        this.geometry = index.geometry();
        this.index = index;
        this.dimensionDir = storage.getDimensionPath(key);
    }

    public ServerLevel parent() {
        return parent;
    }

    public int lattice() {
        return lattice;
    }

    public LatticeGeometry geometry() {
        return geometry;
    }

    public LatticeIndex index() {
        return index;
    }

    /** Edge of one cell of this lattice in world blocks. */
    public double scale() {
        return Math.scalb(1.0D, lattice);
    }

    // ------------------------------------------------------------------ blocks

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int updateFlags, int updateLimit) {
        if (Trusted.begin(this, pos)) return rawSetBlock(pos, state, updateFlags, updateLimit);
        return LatticeWorld.of(parent).vanillaWrite(this, pos, state, updateFlags, updateLimit);
    }

    /** The write itself, past the guard. Marks the chunk as holding data. */
    boolean rawSetBlock(BlockPos pos, BlockState state, int updateFlags, int updateLimit) {
        if (!state.isAir()) markData(pos.getX() >> 4, pos.getZ() >> 4);
        return super.setBlock(pos, state, updateFlags, updateLimit);
    }

    void markData(int chunkX, int chunkZ) {
        if (index.mark(chunkX, chunkZ)) TicketMirror.refresh(this, chunkX, chunkZ);
    }

    /** The stored state at a level position, air for chunks without data (never loads those). */
    BlockState readStored(int x, int levelY, int z) {
        if (levelY < geometry.minY() || levelY >= geometry.minY() + geometry.height()) return AIR;
        if (!index.has(x >> 4, z >> 4)) return AIR;
        return getBlockState(new BlockPos(x, levelY, z));
    }

    private static final BlockState AIR = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

    // ------------------------------------------------------------------ entities

    // Lattice levels hold no entities (DESIGN.md 8.1). Until entity export
    // (P5) exists, anything spawned here is dropped.

    @Override
    public boolean addFreshEntity(Entity entity) {
        return false;
    }

    @Override
    public boolean addWithUUID(Entity entity) {
        return false;
    }

    @Override
    public void addDuringTeleport(Entity entity) {
    }

    @Override
    public boolean tryAddFreshEntityWithPassengers(Entity entity) {
        return false;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void save(@Nullable ProgressListener progressListener, boolean flush, boolean noSave) {
        super.save(progressListener, flush, noSave);
        if (!noSave) index.save(dimensionDir);
    }

    @Override
    public String toString() {
        return "LatticeLevel[" + dimension().identifier() + "]";
    }
}
