package gulliverblocks.lattice;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * The level that stores lattice k of one world dimension (DESIGN.md 5) or,
 * for a fine lattice, one tile of it (5.3). A completely ordinary server
 * level, so vanilla and every mod run in it unchanged; what differs: block
 * writes pass the ownership guard, entities are never added (P5 exports them
 * to the world instead), saving also writes the lattice index, and the seam
 * bands of a tile hold inert copies of the neighbouring tiles' border rows.
 *
 * Coordinates: a coarse lattice's level x/z are absolute lattice x/z. A tile
 * spans 2^24 absolute lattice blocks per axis; its level x = absolute x -
 * tileX * 2^24 - 2^23, so its own cells are level x in [-2^23, 2^23) and the
 * 16-block bands (one chunk column) lie just outside on every side.
 */
public final class LatticeLevel extends ServerLevel implements gulliverblocks.frame.FrameSpace {
    public static final int TILE_BITS = 24;
    public static final int HALF = 1 << (TILE_BITS - 1);
    static final int HALF_CHUNKS = HALF >> 4;
    /** Mirror copies are inert: no onPlace, no drops, no block-entity side effects; their neighbours are told. */
    //#if MC >= 1.21.2
    private static final int MIRROR_FLAGS = Block.UPDATE_NEIGHBORS | Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS
            | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;
    //#else
    //$$ // the chunk write takes these two flags from version/SideEffects before 1.21.2 (D445)
    //$$ private static final int MIRROR_FLAGS = Block.UPDATE_NEIGHBORS | Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS
    //$$         | gulliverblocks.version.SideEffects.SKIP_BLOCK_ENTITY_SIDEEFFECTS | gulliverblocks.version.SideEffects.SKIP_ON_PLACE;
    //#endif
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final ServerLevel parent;
    private final int lattice;
    private final boolean tiled;
    private final int tileX, tileZ;
    /** Vertical page (D100), -1 when the lattice fits one level. */
    private final int page;
    /** The lattice's pages when it is paged, else null. */
    private final @Nullable LatticePages pages;
    private final LatticeGeometry geometry;
    private final LatticeIndex index;
    private final Path dimensionDir;
    final TicketMirror.Mirror mirror = new TicketMirror.Mirror();
    /** The tiles of the coarser fine lattices over this one, by -j; read by the light thread (seam/LightView). */
    private volatile LatticeLevel[] lightParents = new LatticeLevel[0];

    LatticeLevel(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess storage,
                 ServerLevel parent, ResourceKey<Level> key, LevelStem stem, LatticeIndex index) {
        //#if MC >= 26.1
        super(server, executor, storage, new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
                key, stem, false, BiomeManager.obfuscateSeed(server.getWorldGenSettings().options().seed()), List.of(), false);
        //#elif MC >= 1.21.2
        //$$ super(server, executor, storage, new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
        //$$         key, stem, false, BiomeManager.obfuscateSeed(server.getWorldData().worldGenOptions().seed()), List.of(), false, null);
        //#else
        //$$ super(server, executor, storage, new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
        //$$         key, stem, NO_PROGRESS, false, BiomeManager.obfuscateSeed(server.getWorldData().worldGenOptions().seed()), List.of(), false, null);
        //#endif
        this.parent = parent;
        this.lattice = index.geometry().lattice();
        this.tiled = lattice < 0;
        this.tileX = index.tileX();
        this.tileZ = index.tileZ();
        this.page = index.page();
        this.pages = page >= 0 ? LatticeGeometry.pages(parent.dimensionType(), lattice) : null;
        this.geometry = index.geometry();
        this.index = index;
        this.dimensionDir = storage.getDimensionPath(key);
    }

    //#if MC < 1.21.2
    //$$ /** Before 1.21.2 a server level reports its spawn chunks' progress: a lattice level has nobody to tell. */
    //$$ private static final net.minecraft.server.level.progress.ChunkProgressListener NO_PROGRESS = new net.minecraft.server.level.progress.ChunkProgressListener() {
    //$$     @Override
    //$$     public void updateSpawnPos(ChunkPos center) {
    //$$     }
    //$$
    //$$     @Override
    //$$     public void onStatusChange(ChunkPos pos, net.minecraft.world.level.chunk.status.@Nullable ChunkStatus status) {
    //$$     }
    //$$
    //$$     @Override
    //$$     public void start() {
    //$$     }
    //$$
    //$$     @Override
    //$$     public void stop() {
    //$$     }
    //$$ };
    //$$
    //#endif
    public ServerLevel parent() {
        return parent;
    }

    public int lattice() {
        return lattice;
    }

    public int tileX() {
        return tileX;
    }

    public int tileZ() {
        return tileZ;
    }

    public int page() {
        return page;
    }

    /** The lattice's pages when this level is one of them, else null. */
    public @Nullable LatticePages pages() {
        return pages;
    }

    public LatticeGeometry geometry() {
        return geometry;
    }

    public LatticeIndex index() {
        return index;
    }

    /** The tile of fine lattice j (k &lt; j &lt; 0) holding this level's cells, or null; safe on the light thread. */
    public @Nullable LatticeLevel lightParent(int j) {
        LatticeLevel[] a = lightParents;
        return j < 0 && -j < a.length ? a[-j] : null;
    }

    void lightParents(LatticeLevel[] parents) {
        this.lightParents = parents;
    }

    /** Edge of one cell of this lattice in world blocks. */
    public double scale() {
        return Math.scalb(1.0D, lattice);
    }

    // ------------------------------------------------------------------ coordinates

    @Override
    public int originX() {
        return toAbsX(0);
    }

    @Override
    public int originY() {
        return geometry.yOffset();
    }

    @Override
    public int originZ() {
        return toAbsZ(0);
    }

    public int toAbsX(int x) {
        return tiled ? (tileX << TILE_BITS) + x + HALF : x;
    }

    public int toAbsZ(int z) {
        return tiled ? (tileZ << TILE_BITS) + z + HALF : z;
    }

    public int toLocalX(int absX) {
        return tiled ? absX - (tileX << TILE_BITS) - HALF : absX;
    }

    public int toLocalZ(int absZ) {
        return tiled ? absZ - (tileZ << TILE_BITS) - HALF : absZ;
    }

    public int toAbsChunkX(int cx) {
        return tiled ? (tileX << (TILE_BITS - 4)) + cx + HALF_CHUNKS : cx;
    }

    public int toAbsChunkZ(int cz) {
        return tiled ? (tileZ << (TILE_BITS - 4)) + cz + HALF_CHUNKS : cz;
    }

    public int toLocalChunkX(int absCx) {
        return tiled ? absCx - (tileX << (TILE_BITS - 4)) - HALF_CHUNKS : absCx;
    }

    public int toLocalChunkZ(int absCz) {
        return tiled ? absCz - (tileZ << (TILE_BITS - 4)) - HALF_CHUNKS : absCz;
    }

    /** Level position of an absolute lattice cell. */
    public BlockPos levelPos(int absX, int absY, int absZ) {
        return new BlockPos(toLocalX(absX), geometry.toLevelY(absY), toLocalZ(absZ));
    }

    /** Tile owning an absolute lattice x (or z) of a fine lattice. */
    public static int tileOf(int abs) {
        return abs >> TILE_BITS;
    }

    /** Whether a level position lies in a seam band (it belongs to a neighbouring tile). */
    public boolean isBand(int x, int z) {
        return tiled && (x < -HALF || x >= HALF || z < -HALF || z >= HALF);
    }

    public boolean isBandChunk(int cx, int cz) {
        return tiled && (cx < -HALF_CHUNKS || cx >= HALF_CHUNKS || cz < -HALF_CHUNKS || cz >= HALF_CHUNKS);
    }

    /** Whether a level position lies in a band of a tile or (paged lattice) of a page: it belongs to a neighbour. */
    public boolean isBand(int x, int y, int z) {
        return isBand(x, z) || pages != null && pages.isBandY(y);
    }

    /** Whether section y of this level is a page band (whole sections, D101); never for unpaged levels. */
    public boolean isBandSection(int sectionY) {
        return pages != null && pages.isBandSection(sectionY);
    }

    /** Whether an own position is close enough to the tile edge to be mirrored into a neighbour's band. */
    boolean nearEdge(int x, int z) {
        return tiled && (x < -HALF + 16 || x >= HALF - 16 || z < -HALF + 16 || z >= HALF - 16);
    }

    /** Whether an own position is mirrored into a neighbour's band, a tile's or (paged lattice) a page's. */
    boolean nearEdge(int x, int y, int z) {
        return nearEdge(x, z) || pages != null && pages.nearEdge(page, geometry.toAbsY(y)) != 0;
    }

    /** Whether an absolute cell is inside this level's own cells or its bands. */
    boolean reaches(int absX, int absZ) {
        int x = toLocalX(absX), z = toLocalZ(absZ);
        return x >= -HALF - 16 && x < HALF + 16 && z >= -HALF - 16 && z < HALF + 16;
    }

    /** As {@link #reaches(int, int)}, and for a page also within the page's own rows or its bands. */
    boolean reaches(int absX, int absY, int absZ) {
        return reaches(absX, absZ) && (pages == null || pages.reaches(page, absY));
    }

    // ------------------------------------------------------------------ blocks

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int updateFlags, int updateLimit) {
        if (Trusted.begin(this, pos)) return rawSetBlock(pos, state, updateFlags, updateLimit);
        if (isBand(pos.getX(), pos.getY(), pos.getZ())) return LatticeWorld.of(parent).forwardBandWrite(this, pos, state, updateFlags, updateLimit);
        return LatticeWorld.of(parent).vanillaWrite(this, pos, state, updateFlags, updateLimit);
    }

    /** The write itself, past the guard. Marks the chunk as holding data and mirrors border rows. */
    boolean rawSetBlock(BlockPos pos, BlockState state, int updateFlags, int updateLimit) {
        if (!state.isAir()) markData(pos.getX() >> 4, pos.getZ() >> 4);
        // what finer light engines see of this cell (seam/LightView); the finest lattice has none below it
        BlockState before = tiled && lattice > gulliverblocks.GBConfig.INSTANCE.minLattice ? rawState(pos) : null;
        if (tiled) LatticeWorld.of(parent).beforeFineWrite(this, pos);
        boolean ok = super.setBlock(pos, state, updateFlags, updateLimit);
        if (!ok) return false;
        LatticeWorld w = LatticeWorld.of(parent);
        if (before != null) gulliverblocks.seam.LightView.changed(w, new gulliverblocks.lattice.octree.LatticeOctree.Cell(lattice,
                toAbsX(pos.getX()), geometry.toAbsY(pos.getY()), toAbsZ(pos.getZ())), before, state);
        if (nearEdge(pos.getX(), pos.getY(), pos.getZ())) w.mirrorToNeighbours(this, pos, rawState(pos));
        if (tiled) {
            w.onFineWrite(this, pos, state);
            // a change deep inside a split cell reaches the blocks beside it at once (D382)
            if ((updateFlags & Block.UPDATE_KNOWN_SHAPE) == 0 && updateLimit > 0) gulliverblocks.seam.SeamRedstone.fineChanged(w, this, pos, state);
        } else {
            w.onCoarseWrite(this, pos);
        }
        return true;
    }

    /** Writes an inert copy of a neighbouring tile's cell into a band. */
    void mirrorWrite(BlockPos pos, BlockState state) {
        if (!state.isAir()) markData(pos.getX() >> 4, pos.getZ() >> 4);
        else if (!index.has(pos.getX() >> 4, pos.getZ() >> 4)) return;
        Trusted.write(this, pos, () -> super.setBlock(pos, state, MIRROR_FLAGS, Block.UPDATE_LIMIT));
    }

    void markData(int chunkX, int chunkZ) {
        if (index.mark(chunkX, chunkZ)) TicketMirror.refresh(this, chunkX, chunkZ);
    }

    /** The stored state at a level position, air for chunks without data (never loads those). */
    BlockState readStored(int x, int levelY, int z) {
        if (levelY < geometry.minY() || levelY >= geometry.minY() + geometry.height()) return AIR;
        if (!index.has(x >> 4, z >> 4)) return AIR;
        return rawState(new BlockPos(x, levelY, z));
    }

    /** The state stored in the chunk, without the view. */
    public BlockState rawState(BlockPos pos) {
        return super.getBlockState(pos);
    }

    /**
     * The view (DESIGN.md 5.2): where a fine lattice stores air, the cell is
     * either real air or covered by coarser content, and then vanilla code
     * here sees the slice of that content.
     */
    @Override
    public BlockState getBlockState(BlockPos pos) {
        BlockState st = super.getBlockState(pos);
        if (!st.isAir() || isBand(pos.getX(), pos.getY(), pos.getZ())) return st;
        if (pos.getY() < geometry.minY() || pos.getY() >= geometry.minY() + geometry.height()) return st;
        if (!tiled) {
            return LatticeWorld.of(parent).coarseView(new gulliverblocks.lattice.octree.LatticeOctree.Cell(lattice,
                    pos.getX(), geometry.toAbsY(pos.getY()), pos.getZ()));
        }
        return LatticeWorld.of(parent).viewOfAir(this, pos);
    }

    @Override
    public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    // ------------------------------------------------------------------ light (DESIGN.md 6.6)

    @Override
    public int getBrightness(net.minecraft.world.level.LightLayer layer, BlockPos pos) {
        if (!tiled) return super.getBrightness(layer, pos);
        return LatticeWorld.of(parent).composedLight(layer, lattice,
                new gulliverblocks.lattice.octree.LatticeOctree.Cell(lattice, toAbsX(pos.getX()), geometry.toAbsY(pos.getY()), toAbsZ(pos.getZ())));
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darkening) {
        if (!tiled) return super.getRawBrightness(pos, darkening);
        int sky = getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - darkening;
        return Math.max(sky, getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos));
    }

    // ------------------------------------------------------------------ climate (DESIGN.md 13)

    /** The biome is the real world's at the mapped spot. */
    @Override
    public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getBiome(BlockPos pos) {
        return parent.getBiome(Climate.toWorld(this, pos));
    }

    //#if MC >= 1.20.5
    @Override
    public void tickPrecipitation(BlockPos pos) {
        Climate.run(this, () -> super.tickPrecipitation(pos));
    }
    //#else
    //$$ /** Before 1.20.5 the precipitation is part of the chunk's tick. */
    //$$ @Override
    //$$ public void tickChunk(net.minecraft.world.level.chunk.LevelChunk chunk, int randomTickSpeed) {
    //$$     Climate.run(this, () -> super.tickChunk(chunk, randomTickSpeed));
    //$$ }
    //#endif

    //#if MC < 1.21.2
    //$$ /**
    //$$  * Before 1.21.5 a level without players stops ticking its entities and block entities after 300 ticks; the
    //$$  * newer lattice ticket keeps its dimension active. Here a lattice level with mirrored tickets stays awake (D446).
    //$$  */
    //$$ @Override
    //$$ public void tick(java.util.function.BooleanSupplier hasTimeLeft) {
    //$$     if (!mirror.radius.isEmpty()) resetEmptyTime();
    //$$     super.tick(hasTimeLeft);
    //$$ }
    //$$
    //#endif

    //#if MC >= 1.21.11
    /** Fire spreads where it would in the world: lattice levels have no players of their own (P5, D78). */
    @Override
    public boolean canSpreadFireAround(BlockPos pos) {
        return parent.canSpreadFireAround(Climate.toWorld(this, pos));
    }
    //#endif

    // ------------------------------------------------------------------ sounds (DESIGN.md 6.7)

    /**
     * Sounds play in the world at the mapped position, for each listener as big as the block is to it (D288):
     * volume x r, pitch x r^(-1/2) with r = 2^k / listener size. A 1/8 player hears 1/8 blocks as a normal
     * player hears normal ones (they used to come at 1/8 volume and twice the pitch: "missing").
     */
    @Override
    //#if MC >= 1.21.2
    public void playSeededSound(@Nullable Entity except, double x, double y, double z, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
                                net.minecraft.sounds.SoundSource source, float volume, float pitch, long seed) {
    //#else
    //$$ public void playSeededSound(net.minecraft.world.entity.player.@Nullable Player except, double x, double y, double z,
    //$$                             net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound, net.minecraft.sounds.SoundSource source,
    //$$                             float volume, float pitch, long seed) {
    //#endif
        LatticeEffects.sound(this, except, x, y, z, sound, source, volume, pitch, seed);
    }

    /** A sound following an entity (a framed body's): to the world's listeners around it (D326), not into the lattice dimension. */
    @Override
    //#if MC >= 1.21.2
    public void playSeededSound(@Nullable Entity except, Entity sourceEntity, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
                                net.minecraft.sounds.SoundSource source, float volume, float pitch, long seed) {
    //#else
    //$$ public void playSeededSound(net.minecraft.world.entity.player.@Nullable Player except, Entity sourceEntity,
    //$$                             net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound, net.minecraft.sounds.SoundSource source,
    //$$                             float volume, float pitch, long seed) {
    //#endif
        LatticeEffects.entitySound(this, except, sourceEntity, sound, source, volume, pitch, seed);
    }

    /** A global level event (end portal, wither) plays in the world for everyone, wherever they really are (D326). */
    @Override
    public void globalLevelEvent(int type, BlockPos pos, int data) {
        if (parent.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.GLOBAL_SOUND_EVENTS)) LatticeEffects.globalLevelEvent(this, type, pos, data);
        else levelEvent(null, type, pos, data);
    }

    /** Particles sent from here (sculk vibrations, pot dust, jukebox notes...) reach the world's players at this lattice's scale (D325). */
    //#if MC >= 26.3
    @Override
    public <T extends net.minecraft.core.particles.ParticleOptions> int sendParticles(T particle, boolean overrideLimiter, boolean alwaysShow,
            double x, double y, double z, int count, double xDist, double yDist, double zDist, double xSpeed, double ySpeed, double zSpeed,
            net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket.RandomizationType randomizationType) {
        return LatticeEffects.particles(this, particle, overrideLimiter, alwaysShow, x, y, z, count, xDist, yDist, zDist, xSpeed, ySpeed, zSpeed,
                randomizationType);
    }
    //#elif MC >= 1.21.2
    //$$ @Override
    //$$ public <T extends net.minecraft.core.particles.ParticleOptions> int sendParticles(T particle, boolean overrideLimiter, boolean alwaysShow,
    //$$         double x, double y, double z, int count, double xDist, double yDist, double zDist, double speed) {
    //$$     return LatticeEffects.particles(this, particle, overrideLimiter, alwaysShow, x, y, z, count, xDist, yDist, zDist, speed);
    //$$ }
    //#else
    //$$ // before 1.21.2 the server's particles have no limiter override (its packet carries it, false here)
    //$$ @Override
    //$$ public <T extends net.minecraft.core.particles.ParticleOptions> int sendParticles(T particle, double x, double y, double z, int count,
    //$$         double xDist, double yDist, double zDist, double speed) {
    //$$     return LatticeEffects.particles(this, particle, false, false, x, y, z, count, xDist, yDist, zDist, speed);
    //$$ }
    //#endif

    /**
     * A block-entity-only update (sign text, campfire items, conduit, shelf, spawner and vault displays) reaches
     * the players who see the chunk (D322): vanilla sends it through the chunk holder, which has no lattice viewers.
     */
    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState old, BlockState current, @Block.UpdateFlags int updateFlags) {
        super.sendBlockUpdated(pos, old, current, updateFlags);
        LatticeChunkTracker.onBlockChanged(this, pos);
    }

    /** Band cells are copies: their block entity is the owner tile's. */
    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        if (isBand(pos.getX(), pos.getY(), pos.getZ())) {
            int ax = toAbsX(pos.getX()), az = toAbsZ(pos.getZ());
            int ay = geometry.toAbsY(pos.getY());
            LatticeLevel owner = LatticeWorld.of(parent).tileAt(lattice, ax, ay, az);
            if (owner == null || owner == this) return null;
            return owner.getBlockEntity(owner.levelPos(ax, ay, az));
        }
        return super.getBlockEntity(pos);
    }

    /** Band chunks never tick: their content ticks in the tile that owns it. */
    @Override
    public boolean shouldTickBlocksAt(long chunkPos) {
        if (tiled && isBandChunk(ChunkPos.getX(chunkPos), ChunkPos.getZ(chunkPos))) return false;
        return super.shouldTickBlocksAt(chunkPos);
    }

    /**
     * A chunk starts ticking (loaded, or ticketed again): the slices of coarse fluid stored in it wake (D424). Vanilla
     * keeps a pending fluid tick in the chunk; a world saved before slices were woken has none, and its 1/8 channel
     * beside a normal pond would stay dry until something next to it changed.
     */
    @Override
    public void startTickingChunk(net.minecraft.world.level.chunk.LevelChunk chunk) {
        super.startTickingChunk(chunk);
        if (tiled && !isBandChunk(chunk.getPos().x(), chunk.getPos().z())) gulliverblocks.matter.FluidMatter.wakeChunk(this, chunk);
    }

    /** Nor do the band rows of a page (D176): a block entity copied there has its ticker, but it ticks in the page that owns it. */
    @Override
    public boolean shouldTickBlocksAt(BlockPos pos) {
        if (pages != null && pages.isBandY(pos.getY())) return false;
        return super.shouldTickBlocksAt(pos);
    }

    // ------------------------------------------------------------------ entities

    // Lattice levels hold no entities (DESIGN.md 8.1): everything added here
    // goes through the exporter.

    @Override
    public boolean addFreshEntity(Entity entity) {
        return EntityExport.get().export(this, entity);
    }

    @Override
    public boolean addWithUUID(Entity entity) {
        return EntityExport.get().export(this, entity);
    }

    @Override
    public void addDuringTeleport(Entity entity) {
        EntityExport.get().export(this, entity);
    }

    @Override
    public boolean tryAddFreshEntityWithPassengers(Entity entity) {
        return EntityExport.get().export(this, entity);
    }

    /** One export for the whole tree (the exporter takes the riders along); vanilla's default would add every rider a second time (P7). */
    @Override
    public void addFreshEntityWithPassengers(Entity entity) {
        EntityExport.get().export(this, entity);
    }

    // ------------------------------------------------------------------ the world's players and bodies (D351)

    /** A spawner here wakes for the world's players near the mapped position, its range in this lattice's blocks. */
    @Override
    public boolean hasNearbyAlivePlayer(double x, double y, double z, double range) {
        return gulliverblocks.family.Watchers.nearbyAlivePlayer(this, x, y, z, range);
    }

    /** Bodies made here live in the world under the same UUID (a trial spawner's mobs, a conduit's target). */
    @Override
    public @Nullable Entity getEntity(java.util.UUID uuid) {
        Entity e = super.getEntity(uuid);
        return e != null ? e : parent.getEntity(uuid);
    }

    /** Players are the world's (a trial spawner's ominous player, a vault's opener, a sign's editor). */
    @Override
    public net.minecraft.world.entity.player.@Nullable Player getPlayerByUUID(java.util.UUID uuid) {
        return parent.getPlayerByUUID(uuid);
    }

    // ------------------------------------------------------------------ bodies in frames (DESIGN.md 7.3)

    // While a body's Scale Frame is active in this level, entity queries go
    // through the Entity Window and collisions see the view (covers and
    // splits included) without creating chunks that hold no data.

    @Override
    public List<Entity> getEntities(@Nullable Entity except, net.minecraft.world.phys.AABB bb, java.util.function.Predicate<? super Entity> selector) {
        return gulliverblocks.frame.EntityWindow.entities(this, except, bb, selector);
    }

    @Override
    public <T extends Entity> void getEntities(net.minecraft.world.level.entity.EntityTypeTest<Entity, T> type, net.minecraft.world.phys.AABB bb,
                                               java.util.function.Predicate<? super T> selector, List<? super T> output, int maxResults) {
        gulliverblocks.frame.EntityWindow.entities(this, type, bb, selector, output, maxResults);
    }

    @Override
    public List<net.minecraft.world.phys.shapes.VoxelShape> getEntityCollisions(@Nullable Entity source, net.minecraft.world.phys.AABB area) {
        return gulliverblocks.frame.EntityWindow.collisions(this, source, area);
    }

    /**
     * An explosion set off here while a body is framed in this level (a
     * framed fireball or TNT minecart, a bed a framed player uses) is an
     * explosion of the world (P3 rest, D142): it runs there at the mapped
     * position with power x 2^k, the framed body stepping outside, so
     * entities are hit once and in world units; P5's passes then bring it
     * back to every lattice, this one included, at its own power.
     */
    //#if MC >= 1.21.2
    @Override
    public void explode(@Nullable Entity source, net.minecraft.world.damagesource.@Nullable DamageSource damageSource,
                        net.minecraft.world.level.@Nullable ExplosionDamageCalculator damageCalculator, double x, double y, double z, float r, boolean fire,
                        Level.ExplosionInteraction interactionType, net.minecraft.core.particles.ParticleOptions smallExplosionParticles,
                        net.minecraft.core.particles.ParticleOptions largeExplosionParticles,
                        net.minecraft.util.random.WeightedList<net.minecraft.core.particles.ExplosionParticleInfo> blockParticles,
                        net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> explosionSound) {
        Entity framed = gulliverblocks.frame.ScaleFrame.framedIn(this);
        if (framed == null || gulliverblocks.matter.Explosions.inPass()) {
            super.explode(source, damageSource, damageCalculator, x, y, z, r, fire, interactionType, smallExplosionParticles, largeExplosionParticles,
                    blockParticles, explosionSound);
            return;
        }
        net.minecraft.world.phys.Vec3 at = gulliverblocks.frame.ScaleFrame.toWorld(this, new net.minecraft.world.phys.Vec3(x, y, z));
        float power = (float) (r * scale());
        if (blastProbe != null && source != null) blastProbe.accept(source, power);
        gulliverblocks.frame.ScaleFrame.outside(framed, () -> parent.explode(source, damageSource, damageCalculator, at.x, at.y, at.z, power, fire,
                interactionType, smallExplosionParticles, largeExplosionParticles, blockParticles, explosionSound));
    }
    //#elif MC < 1.20.5
    //$$ @Override
    //$$ public net.minecraft.world.level.Explosion explode(@Nullable Entity source, net.minecraft.world.damagesource.@Nullable DamageSource damageSource,
    //$$         net.minecraft.world.level.@Nullable ExplosionDamageCalculator damageCalculator, double x, double y, double z, float r, boolean fire,
    //$$         Level.ExplosionInteraction interactionType) {
    //$$     Entity framed = gulliverblocks.frame.ScaleFrame.framedIn(this);
    //$$     if (framed == null || gulliverblocks.matter.Explosions.inPass()) return super.explode(source, damageSource, damageCalculator, x, y, z, r, fire, interactionType);
    //$$     net.minecraft.world.phys.Vec3 at = gulliverblocks.frame.ScaleFrame.toWorld(this, new net.minecraft.world.phys.Vec3(x, y, z));
    //$$     float power = (float) (r * scale());
    //$$     if (blastProbe != null && source != null) blastProbe.accept(source, power);
    //$$     net.minecraft.world.level.Explosion[] out = new net.minecraft.world.level.Explosion[1];
    //$$     gulliverblocks.frame.ScaleFrame.outside(framed, () -> out[0] = parent.explode(source, damageSource, damageCalculator, at.x, at.y, at.z, power, fire, interactionType));
    //$$     return out[0];
    //$$ }
    //#else
    //$$ @Override
    //$$ public net.minecraft.world.level.Explosion explode(@Nullable Entity source, net.minecraft.world.damagesource.@Nullable DamageSource damageSource,
    //$$         net.minecraft.world.level.@Nullable ExplosionDamageCalculator damageCalculator, double x, double y, double z, float r, boolean fire,
    //$$         Level.ExplosionInteraction interactionType, net.minecraft.core.particles.ParticleOptions smallExplosionParticles,
    //$$         net.minecraft.core.particles.ParticleOptions largeExplosionParticles, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> explosionSound) {
    //$$     Entity framed = gulliverblocks.frame.ScaleFrame.framedIn(this);
    //$$     if (framed == null || gulliverblocks.matter.Explosions.inPass()) {
    //$$         return super.explode(source, damageSource, damageCalculator, x, y, z, r, fire, interactionType, smallExplosionParticles,
    //$$                 largeExplosionParticles, explosionSound);
    //$$     }
    //$$     net.minecraft.world.phys.Vec3 at = gulliverblocks.frame.ScaleFrame.toWorld(this, new net.minecraft.world.phys.Vec3(x, y, z));
    //$$     float power = (float) (r * scale());
    //$$     if (blastProbe != null && source != null) blastProbe.accept(source, power);
    //$$     net.minecraft.world.level.Explosion[] out = new net.minecraft.world.level.Explosion[1];
    //$$     gulliverblocks.frame.ScaleFrame.outside(framed, () -> out[0] = parent.explode(source, damageSource, damageCalculator, at.x, at.y, at.z, power,
    //$$             fire, interactionType, smallExplosionParticles, largeExplosionParticles, explosionSound));
    //$$     return out[0];
    //$$ }
    //#endif

    /** Self-test probe: the source and world power of an explosion passed on to the world. */
    public static java.util.function.BiConsumer<Entity, Float> blastProbe;

    /** While a body is framed here every chunk answers (through the view): its fall and support checks must not see "unloaded" (P3 gaps). */
    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return gulliverblocks.frame.ScaleFrame.framedIn(this) != null || super.hasChunk(chunkX, chunkZ);
    }

    @Override
    public net.minecraft.world.level.@Nullable BlockGetter getChunkForCollisions(int chunkX, int chunkZ) {
        if (gulliverblocks.frame.ScaleFrame.framedIn(this) == null) return super.getChunkForCollisions(chunkX, chunkZ);
        return viewGetter;
    }

    private final net.minecraft.world.level.BlockGetter viewGetter = new net.minecraft.world.level.BlockGetter() {
        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return index.has(pos.getX() >> 4, pos.getZ() >> 4) ? LatticeLevel.this.getBlockEntity(pos) : null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return viewState(pos);
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
            return viewState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return LatticeLevel.this.getHeight();
        }

        @Override
        public int getMinY() {
            return LatticeLevel.this.getMinY();
        }
    };

    /**
     * Game events are heard here and in the world at the mapped position (D328): a framed body's after its frame
     * (Appendix A), every other one (a door opened by redstone, a container, a jukebox) at once. An event brought
     * in from the world isn't sent back.
     */
    @Override
    public void gameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event, net.minecraft.world.phys.Vec3 pos,
                          net.minecraft.world.level.gameevent.GameEvent.Context context) {
        super.gameEvent(event, pos, context);
        if (LatticeEffects.intoLattice()) return;
        if (!gulliverblocks.frame.ScaleFrame.deferGameEvent(this, event, pos, context)) LatticeEffects.gameEventToWorld(this, event, pos, context);
    }

    /** A game event of the world, heard here at its lattice position (LatticeEffects.gameEventToLattices). */
    void postGameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event, net.minecraft.world.phys.Vec3 pos,
                       net.minecraft.world.level.gameevent.GameEvent.Context context) {
        super.gameEvent(event, pos, context);
    }

    /** The view at a level position; chunks without data are answered by the view alone, never loaded. */
    public BlockState viewState(BlockPos pos) {
        if (index.has(pos.getX() >> 4, pos.getZ() >> 4)) return getBlockState(pos);
        if (isBand(pos.getX(), pos.getY(), pos.getZ())) return AIR;
        if (pos.getY() < geometry.minY() || pos.getY() >= geometry.minY() + geometry.height()) return AIR;
        if (!tiled) {
            return LatticeWorld.of(parent).coarseView(new gulliverblocks.lattice.octree.LatticeOctree.Cell(lattice,
                    pos.getX(), geometry.toAbsY(pos.getY()), pos.getZ()));
        }
        return LatticeWorld.of(parent).viewOfAir(this, pos);
    }

    /** Entity events of a framed body (P7: a villager's particles when it claims a bed in its frame) go to the world's trackers. */
    @Override
    public void broadcastEntityEvent(Entity entity, byte event) {
        // a body made here was exported as a copy: vanilla's poof of a spawned mob (spawnAnim) names the original (D329)
        Entity copy = entity.level() == this && gulliverblocks.frame.ScaleFrame.activeFrame(entity) == null ? gulliverblocks.matter.Exporter.exportedAs(entity) : null;
        parent.broadcastEntityEvent(copy != null ? copy : entity, event);
    }

    //#if MC >= 1.20.5
    /**
     * No path type cache (P7, D93): the view also depends on the world's
     * content, which never invalidates a cache keyed by lattice positions.
     */
    @Override
    public net.minecraft.world.level.pathfinder.@Nullable PathTypeCache getPathTypeCache() {
        return null;
    }
    //#endif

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
