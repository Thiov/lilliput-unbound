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
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import org.jspecify.annotations.Nullable;

/**
 * The client's copy of one lattice level (DESIGN.md 14.1): a ClientLevel
 * that is never the current level. It holds blocks, block entities and
 * light fed by the lattice packets; it never ticks entities (it has none).
 * Every "this changed, redraw it" call vanilla makes on a client level goes
 * to {@link LatticeRenderer} instead of the world's renderer.
 */
public final class ClientLatticeLevel extends ClientLevel implements gulliverblocks.frame.FrameSpace {
    private final ClientLevel parent;
    private final LatticeKey key;
    private final LatticeGeometry geometry;
    private final LatticeTransform transform;
    private int radius;

    private ClientLatticeLevel(ClientPacketListener connection, ClientLevel parent, LatticeKey key, LatticeGeometry geometry,
                               int radius) {
        //#if MC >= 1.21.2
        super(connection, new ClientLevel.ClientLevelData(parent.getDifficulty(), parent.getLevelData().isHardcore(), false),
                levelKey(key), Holder.direct(geometry.dimensionType(parent.dimensionType())), radius, radius,
                Minecraft.getInstance().levelExtractor, false, 0L, parent.getSeaLevel());
        //#else
        //$$ super(connection, new ClientLevel.ClientLevelData(parent.getDifficulty(), parent.getLevelData().isHardcore(), false),
        //$$         levelKey(key), Holder.direct(geometry.dimensionType(parent.dimensionType())), radius, radius,
        //$$         Minecraft.getInstance()::getProfiler, Minecraft.getInstance().levelRenderer, false, 0L);
        //#endif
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

    // ------------------------------------------------------------------ the local player's Scale Frame (R5 frames, D250)

    @Override
    public int lattice() {
        return key.lattice();
    }

    @Override
    public int originX() {
        return (int) transform.ax();
    }

    @Override
    public int originY() {
        return geometry.yOffset();
    }

    @Override
    public int originZ() {
        return (int) transform.az();
    }

    /** The state stored here (what the lattice packets wrote), without the view; air where no chunk is. */
    public BlockState storedState(BlockPos pos) {
        return super.getBlockState(pos);
    }

    /**
     * While the local player is framed here, vanilla code reads the view
     * (DESIGN.md 5.2) like on the server: stored air is the slice of the
     * coarser block covering the cell, or the aggregate of the finer
     * content inside it ({@link ClientFrames#view}).
     */
    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (gulliverblocks.frame.ScaleFrame.framedInClient(this) == null) return super.getBlockState(pos);
        return ClientFrames.view(this, pos);
    }

    @Override
    public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
        if (gulliverblocks.frame.ScaleFrame.framedInClient(this) == null) return super.getFluidState(pos);
        return ClientFrames.view(this, pos).getFluidState();
    }

    /** Collisions of the framed player see the view everywhere, also where no lattice chunk is stored (D46). */
    @Override
    public net.minecraft.world.level.@Nullable BlockGetter getChunkForCollisions(int chunkX, int chunkZ) {
        if (gulliverblocks.frame.ScaleFrame.framedInClient(this) == null) return super.getChunkForCollisions(chunkX, chunkZ);
        return viewGetter;
    }

    private final net.minecraft.world.level.BlockGetter viewGetter = new net.minecraft.world.level.BlockGetter() {
        @Override
        public net.minecraft.world.level.block.entity.@Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4) ? ClientLatticeLevel.this.getBlockEntity(pos) : null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return ClientLatticeLevel.this.getBlockState(pos);
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
            return ClientLatticeLevel.this.getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return ClientLatticeLevel.this.getHeight();
        }

        @Override
        public int getMinY() {
            return ClientLatticeLevel.this.getMinY();
        }
    };

    // The Entity Window (7.3) of the client frame: entity queries made here see the world's entities,
    // the framed player by its frame box; collision boxes come back in frame coordinates.

    private net.minecraft.world.phys.AABB toWorld(net.minecraft.world.phys.AABB b) {
        return new net.minecraft.world.phys.AABB(transform.toWorldX(b.minX), transform.toWorldY(b.minY), transform.toWorldZ(b.minZ),
                transform.toWorldX(b.maxX), transform.toWorldY(b.maxY), transform.toWorldZ(b.maxZ));
    }

    private net.minecraft.world.phys.AABB toFrame(net.minecraft.world.phys.AABB b) {
        return new net.minecraft.world.phys.AABB(transform.toLevelX(b.minX), transform.toLevelY(b.minY), transform.toLevelZ(b.minZ),
                transform.toLevelX(b.maxX), transform.toLevelY(b.maxY), transform.toLevelZ(b.maxZ));
    }

    @Override
    public java.util.List<Entity> getEntities(@Nullable Entity except, net.minecraft.world.phys.AABB bb,
                                              java.util.function.Predicate<? super Entity> selector) {
        Entity framed = gulliverblocks.frame.ScaleFrame.framedInClient(this);
        if (framed == null) return super.getEntities(except, bb, selector);
        java.util.List<Entity> out = parent.getEntities(except, toWorld(bb), e -> e != framed && selector.test(e));
        if (framed != except && framed.getBoundingBox().intersects(bb) && selector.test(framed)) out.add(framed);
        return out;
    }

    @Override
    public <T extends Entity> void getEntities(net.minecraft.world.level.entity.EntityTypeTest<Entity, T> type, net.minecraft.world.phys.AABB bb,
                                               java.util.function.Predicate<? super T> selector, java.util.List<? super T> output, int maxResults) {
        Entity framed = gulliverblocks.frame.ScaleFrame.framedInClient(this);
        if (framed == null) {
            super.getEntities(type, bb, selector, output, maxResults);
            return;
        }
        parent.getEntities(type, toWorld(bb), e -> e != framed && selector.test(e), output, maxResults);
        if (output.size() >= maxResults) return;
        T self = type.tryCast(framed);
        if (self != null && framed.getBoundingBox().intersects(bb) && selector.test(self)) output.add(self);
    }

    @Override
    public java.util.List<net.minecraft.world.phys.shapes.VoxelShape> getEntityCollisions(@Nullable Entity source, net.minecraft.world.phys.AABB area) {
        Entity framed = gulliverblocks.frame.ScaleFrame.framedInClient(this);
        if (framed == null) return super.getEntityCollisions(source, area);
        if (area.getSize() < 1.0E-7) return java.util.List.of();
        java.util.function.Predicate<Entity> canCollide = source == null ? net.minecraft.world.entity.EntitySelector.CAN_BE_COLLIDED_WITH
                : net.minecraft.world.entity.EntitySelector.NO_SPECTATORS.and(source::canCollideWith);
        java.util.List<Entity> found = getEntities(source, area.inflate(1.0E-7), canCollide);
        if (found.isEmpty()) return java.util.List.of();
        java.util.List<net.minecraft.world.phys.shapes.VoxelShape> shapes = new java.util.ArrayList<>(found.size());
        for (Entity e : found) {
            shapes.add(net.minecraft.world.phys.shapes.Shapes.create(e == framed ? e.getBoundingBox() : toFrame(e.getBoundingBox())));
        }
        return shapes;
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

    //#if MC < 1.21.2
    //$$ /**
    //$$  * Before 1.21.2 level events are played by the world's level renderer in its own level: with this level swapped in
    //$$  * for the call they play here, through this level's sounds and particles, like the newer versions' own handler (D454).
    //$$  */
    //$$ @Override
    //$$ public void levelEvent(net.minecraft.world.entity.player.@Nullable Player except, int type, BlockPos pos, int data) {
    //$$     gulliverblocks.mixin.client.LevelRendererLevelAccessorClassic r = (gulliverblocks.mixin.client.LevelRendererLevelAccessorClassic) Minecraft.getInstance().levelRenderer;
    //$$     ClientLevel before = r.gb$level();
    //$$     r.gb$setLevel(this);
    //$$     try {
    //$$         super.levelEvent(except, type, pos, data);
    //$$     } finally {
    //$$         r.gb$setLevel(before);
    //$$     }
    //$$ }
    //$$
    //$$ /** Lilliput ticks a lattice level's block entities itself (ClientLattices): protected before 1.21.2. */
    //$$ @Override
    //$$ public void tickBlockEntities() {
    //$$     super.tickBlockEntities();
    //$$ }
    //$$
    //#endif
    @Override
    public void setBlocksDirty(BlockPos pos, BlockState oldState, BlockState newState) {
        LatticeRenderer.blockChanged(this, pos);
    }

    @Override
    public void setSectionDirtyWithNeighbors(int chunkX, int chunkY, int chunkZ) {
        LatticeRenderer.sectionsDirty(this, chunkX - 1, chunkY - 1, chunkZ - 1, chunkX + 1, chunkY + 1, chunkZ + 1);
    }

    //#if MC >= 1.21.2
    @Override
    public void setSectionRangeDirty(int minSectionX, int minSectionY, int minSectionZ, int maxSectionX, int maxSectionY, int maxSectionZ) {
    //#else
    //$$ // (the level has no section range of its own before 1.21.2: Lilliput's own calls)
    //$$ public void setSectionRangeDirty(int minSectionX, int minSectionY, int minSectionZ, int maxSectionX, int maxSectionY, int maxSectionZ) {
    //#endif
        LatticeRenderer.sectionsDirty(this, minSectionX, minSectionY, minSectionZ, maxSectionX, maxSectionY, maxSectionZ);
    }

    // ------------------------------------------------------------------ sounds and particles play in the world (6.7)

    /**
     * How big this lattice's blocks are to the listener (D272): the block size over the local player's own
     * (Gulliver) size. A 1/8 player hears 1/8 blocks as a normal player hears normal ones; normal blocks sound
     * deep and loud to it, and 1/8 blocks quiet and high to a normal player.
     */
    private double heard() {
        net.minecraft.client.player.LocalPlayer p = Minecraft.getInstance().player;
        double body = p == null ? 1.0D : gulliverblocks.api.Bodies.size(p);
        return transform.scale() / Math.max(1.0E-3D, body);
    }

    private float volume(float v) {
        return (float) (v * heard());
    }

    private float pitch(float p) {
        return (float) (p / Math.sqrt(heard()));
    }

    @Override
    public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distanceDelay) {
        parent.playLocalSound(transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z), sound, source, volume(volume), pitch(pitch),
                distanceDelay);
    }

    //#if MC >= 1.21.2
    @Override
    public void playSeededSound(@Nullable Entity except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source,
                                float volume, float pitch, long seed) {
    //#else
    //$$ @Override
    //$$ public void playSeededSound(net.minecraft.world.entity.player.@Nullable Player except, double x, double y, double z, Holder<SoundEvent> sound,
    //$$                             SoundSource source, float volume, float pitch, long seed) {
    //#endif
        // a block used by the (unframed) local player that plays at the player (beehive bottle fill): already a world position
        if (except != null && except == Minecraft.getInstance().player && x == except.getX() && y == except.getY() && z == except.getZ()) {
            parent.playSeededSound(except, x, y, z, sound, source, volume, pitch, seed);
            return;
        }
        parent.playSeededSound(except, transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z), sound, source, volume(volume),
                pitch(pitch), seed);
    }

    /** A jukebox song of this lattice (D327): in the world at the mapped position, as loud and high as the jukebox is big to the listener. */
    public net.minecraft.client.resources.sounds.SimpleSoundInstance jukeboxSong(SoundEvent sound, net.minecraft.world.phys.Vec3 pos) {
        return new net.minecraft.client.resources.sounds.SimpleSoundInstance(sound, SoundSource.RECORDS, volume(4.0F), pitch(1.0F),
                net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom(), transform.toWorldX(pos.x), transform.toWorldY(pos.y),
                transform.toWorldZ(pos.z));
    }

    /**
     * The size particles of lattice blocks are made at (D287): set around the world's particle call, read when the
     * particle engine creates the particle (MixinParticleEngineScaleR5). Client thread only.
     */
    public static float particleScale = 1.0F;

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double xd, double yd, double zd) {
        double s = transform.scale();
        particleScale = (float) s;
        try {
            parent.addParticle(particle, transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z), xd * s, yd * s, zd * s);
        } finally {
            particleScale = 1.0F;
        }
    }

    //#if MC >= 1.21.2
    @Override
    public void addParticle(ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow, double x, double y, double z,
                            double xd, double yd, double zd) {
        double s = transform.scale();
        particleScale = (float) s;
        try {
            parent.addParticle(particle, overrideLimiter, alwaysShow, transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z),
                    xd * s, yd * s, zd * s);
        } finally {
            particleScale = 1.0F;
        }
    }
    //#else
    //$$ @Override
    //$$ public void addParticle(ParticleOptions particle, boolean overrideLimiter, double x, double y, double z, double xd, double yd, double zd) {
    //$$     double s = transform.scale();
    //$$     particleScale = (float) s;
    //$$     try {
    //$$         parent.addParticle(particle, overrideLimiter, transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z), xd * s, yd * s, zd * s);
    //$$     } finally {
    //$$         particleScale = 1.0F;
    //$$     }
    //$$ }
    //#endif

    @Override
    public void addAlwaysVisibleParticle(ParticleOptions particle, double x, double y, double z, double xd, double yd, double zd) {
        double s = transform.scale();
        particleScale = (float) s;
        try {
            parent.addAlwaysVisibleParticle(particle, transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z), xd * s, yd * s, zd * s);
        } finally {
            particleScale = 1.0F;
        }
    }

    @Override
    public void addAlwaysVisibleParticle(ParticleOptions particle, boolean overrideLimiter, double x, double y, double z,
                                         double xd, double yd, double zd) {
        double s = transform.scale();
        particleScale = (float) s;
        try {
            parent.addAlwaysVisibleParticle(particle, overrideLimiter, transform.toWorldX(x), transform.toWorldY(y), transform.toWorldZ(z),
                    xd * s, yd * s, zd * s);
        } finally {
            particleScale = 1.0F;
        }
    }

    /**
     * Vanilla's random block animations (D287: furnace crackle and flames, torch and candle flames, campfire smoke,
     * dripping, portal swirl...) for the lattice blocks around the camera: the client level of the world does this
     * only for its own blocks. Sounds and particles go to the world at the lattice's scale (overrides above).
     */
    void animateAround(double worldX, double worldY, double worldZ) {
        animateTick(net.minecraft.util.Mth.floor(transform.toLevelX(worldX)), net.minecraft.util.Mth.floor(transform.toLevelY(worldY)),
                net.minecraft.util.Mth.floor(transform.toLevelZ(worldZ)));
    }

    /**
     * The burst of a broken block (vanilla's {@code ClientLevel.addDestroyBlockEffect}), drawn in the world at the
     * block's size: the same particles per block, each scaled with the lattice (6.7, D272).
     */
    /** Effects drawn so far (the player scenario checks that mining a lattice block shows and sounds like vanilla). */
    public static int hitEffectsShown, destroyEffectsShown;

    @Override
    public void addDestroyBlockEffect(BlockPos pos, BlockState state) {
        if (state.isAir()) return;
        destroyEffectsShown++;
        net.minecraft.world.phys.shapes.VoxelShape shape = state.getShape(this, pos);
        float s = (float) transform.scale();
        net.minecraft.client.particle.ParticleEngine engine = Minecraft.getInstance().particleEngine;
        shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
            double wx = Math.min(1.0D, x2 - x1), wy = Math.min(1.0D, y2 - y1), wz = Math.min(1.0D, z2 - z1);
            int cx = Math.max(2, net.minecraft.util.Mth.ceil(wx / 0.25D));
            int cy = Math.max(2, net.minecraft.util.Mth.ceil(wy / 0.25D));
            int cz = Math.max(2, net.minecraft.util.Mth.ceil(wz / 0.25D));
            for (int xx = 0; xx < cx; xx++)
                for (int yy = 0; yy < cy; yy++)
                    for (int zz = 0; zz < cz; zz++) {
                        double rx = (xx + 0.5D) / cx, ry = (yy + 0.5D) / cy, rz = (zz + 0.5D) / cz;
                        burst(engine, state, pos.getX() + rx * wx + x1, pos.getY() + ry * wy + y1, pos.getZ() + rz * wz + z1,
                                rx - 0.5D, ry - 0.5D, rz - 0.5D, s, s);
                    }
        });
    }

    /**
     * The hit effects while a lattice block is being mined (vanilla's {@code addBreakingBlockEffects}, every four
     * ticks of held mining, LatticeHandsClient): the block's hit sound and a crack particle, at its size (D272).
     */
    //#if MC >= 26.3
    @Override
    //#endif
    public void addBreakingBlockEffects(BlockPos pos, net.minecraft.core.Direction direction, boolean playSound) {
        BlockState state = getBlockState(pos);
        if (state.isAir() || gulliverblocks.block.LatticeMarkerBlock.is(state)) return;
        hitEffectsShown++;
        if (playSound) {
            net.minecraft.world.level.block.SoundType sound = state.getSoundType();
            playLocalSound(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, sound.getHitSound(), SoundSource.BLOCKS,
                    (sound.getVolume() + 1.0F) / 8.0F, sound.getPitch() * 0.5F, false);
        }
        if (state.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE) return;
        net.minecraft.world.phys.shapes.VoxelShape shape = state.getShape(this, pos);
        if (shape.isEmpty()) return;
        net.minecraft.world.phys.AABB b = shape.bounds();
        net.minecraft.util.RandomSource r = getRandom();
        double x = pos.getX() + r.nextDouble() * (b.maxX - b.minX - 0.2D) + 0.1D + b.minX;
        double y = pos.getY() + r.nextDouble() * (b.maxY - b.minY - 0.2D) + 0.1D + b.minY;
        double z = pos.getZ() + r.nextDouble() * (b.maxZ - b.minZ - 0.2D) + 0.1D + b.minZ;
        switch (direction) {
            case DOWN -> y = pos.getY() + b.minY - 0.1D;
            case UP -> y = pos.getY() + b.maxY + 0.1D;
            case NORTH -> z = pos.getZ() + b.minZ - 0.1D;
            case SOUTH -> z = pos.getZ() + b.maxZ + 0.1D;
            case WEST -> x = pos.getX() + b.minX - 0.1D;
            case EAST -> x = pos.getX() + b.maxX + 0.1D;
        }
        float s = (float) transform.scale();
        burst(Minecraft.getInstance().particleEngine, state, x, y, z, 0.0D, 0.0D, 0.0D, 0.2F * s, 0.6F * s);
    }

    /** One terrain particle at a level position, in the world: speed and size scaled with the lattice. */
    private void burst(net.minecraft.client.particle.ParticleEngine engine, BlockState state, double x, double y, double z,
                       double xa, double ya, double za, float power, float size) {
        double wx = transform.toWorldX(x), wy = transform.toWorldY(y), wz = transform.toWorldZ(z);
        engine.add(new net.minecraft.client.particle.TerrainParticle(parent, wx, wy, wz, xa, ya, za, state, BlockPos.containing(wx, wy, wz))
                .setPower(power).scale(size));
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

    /** The furthest breaking progress on a block (0..9), or -1 when nobody is breaking it. */
    public int breakingAt(long pos) {
        int progress = -1;
        if (breaking.isEmpty()) return progress;
        for (Breaking b : breaking.values()) if (b.pos() == pos) progress = Math.max(progress, b.progress());
        return progress;
    }

    public java.util.Collection<Breaking> breaking() {
        return breaking.values();
    }
}
