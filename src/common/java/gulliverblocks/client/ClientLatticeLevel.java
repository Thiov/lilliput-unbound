package gulliverblocks.client;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.lattice.LatticeGeometry;
import gulliverblocks.network.LatticeKey;
import gulliverblocks.network.LatticePayloads;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * The client's copy of one lattice level (DESIGN.md 14.1): a ClientLevel
 * that is never the current level. It holds blocks, block entities and
 * light fed by the lattice packets; it never ticks entities (it has none).
 * Every "this changed, redraw it" call vanilla makes on a client level goes
 * to {@link LatticeRenderer} instead of the world's renderer.
 */
public final class ClientLatticeLevel extends ClientLevel {
    private final ClientLevel parent;
    private final LatticeKey key;
    private final LatticeGeometry geometry;
    private final LatticeTransform transform;
    private int radius;

    private ClientLatticeLevel(ClientPacketListener connection, ClientLevel parent, LatticeKey key, LatticeGeometry geometry,
                               int radius) {
        super(connection, new ClientLevel.ClientLevelData(parent.getDifficulty(), parent.getLevelData().isHardcore(), false),
                levelKey(key), Holder.direct(geometry.dimensionType(parent.dimensionType())), radius, radius,
                Minecraft.getInstance().levelExtractor, false, 0L, parent.getSeaLevel());
        this.parent = parent;
        this.key = key;
        this.geometry = geometry;
        this.transform = LatticeTransform.of(key.lattice(), key.tileX(), key.tileZ(), geometry.yOffset());
        this.radius = radius;
    }

    static ClientLatticeLevel create(ClientPacketListener connection, ClientLevel parent, LatticeKey key,
                                     LatticePayloads.Shape shape, int radius) {
        LatticeGeometry g = new LatticeGeometry(key.lattice(), shape.minY(), shape.height(), shape.logicalHeight(), shape.yOffset());
        return new ClientLatticeLevel(connection, parent, key, g, radius);
    }

    private static ResourceKey<Level> levelKey(LatticeKey key) {
        return ResourceKey.create(Registries.DIMENSION,
                GulliverBlocks.id("client_lattice/" + key.lattice() + "/" + key.tileX() + "_" + key.tileZ()));
    }

    public ClientLevel parent() {
        return parent;
    }

    public LatticeKey key() {
        return key;
    }

    public LatticeGeometry geometry() {
        return geometry;
    }

    public LatticeTransform transform() {
        return transform;
    }

    public int radius() {
        return radius;
    }

    void growRadius(int r) {
        if (r <= radius) return;
        radius = r;
        getChunkSource().updateViewRadius(r);
    }

    /** Whether a chunk is a seam band (a mirror of the neighbouring tile, D34): read, never drawn. */
    public boolean isBandChunk(int cx, int cz) {
        int half = 1 << (LatticeTransform.TILE_BITS - 5);
        return key.lattice() < 0 && (cx < -half || cx >= half || cz < -half || cz >= half);
    }

    /** Keeps the chunk storage centred on the local player's position in this level. */
    void centreOn(double worldX, double worldZ) {
        int cx = (int) Math.floor(transform.toLevelX(worldX)) >> 4;
        int cz = (int) Math.floor(transform.toLevelZ(worldZ)) >> 4;
        getChunkSource().updateViewCenter(cx, cz);
    }

    // ------------------------------------------------------------------ redraws go to the lattice renderer

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState old, BlockState current, @Block.UpdateFlags int updateFlags) {
        LatticeRenderer.blockChanged(this, pos);
    }

    @Override
    public void setBlocksDirty(BlockPos pos, BlockState oldState, BlockState newState) {
        LatticeRenderer.blockChanged(this, pos);
    }

    @Override
    public void setSectionDirtyWithNeighbors(int chunkX, int chunkY, int chunkZ) {
        LatticeRenderer.sectionsDirty(this, chunkX - 1, chunkY - 1, chunkZ - 1, chunkX + 1, chunkY + 1, chunkZ + 1);
    }

    @Override
    public void setSectionRangeDirty(int minSectionX, int minSectionY, int minSectionZ, int maxSectionX, int maxSectionY, int maxSectionZ) {
        LatticeRenderer.sectionsDirty(this, minSectionX, minSectionY, minSectionZ, maxSectionX, maxSectionY, maxSectionZ);
    }

    /** Breaking progress of one lattice block (14.5), drawn by {@link LatticeRenderer} with the lattice pose. */
    public record Breaking(long pos, int progress) {
    }

    private final Int2ObjectOpenHashMap<Breaking> breaking = new Int2ObjectOpenHashMap<>();

    @Override
    public void destroyBlockProgress(int id, BlockPos pos, int progress) {
        if (progress >= 0 && progress < 10) breaking.put(id, new Breaking(pos.asLong(), progress));
        else breaking.remove(id);
    }

    public java.util.Collection<Breaking> breaking() {
        return breaking.values();
    }
}
