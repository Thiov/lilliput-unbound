package gulliverblocks.life;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.debug.SelfTest;
import gulliverblocks.frame.GulliverFrames;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.matter.Exporter;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Natural spawning per lattice (DESIGN.md 7.6). Lattice levels hold no
 * players, so vanilla's own spawner never runs in them; once a tick this
 * drives vanilla's {@code NaturalSpawner.spawnCategoryForPosition} on the
 * loaded lattice chunks that hold data and lie near a player of the world.
 * Vanilla checks its rules in the lattice (blocks, composed light, the
 * world's biome); what the lattice can't answer is answered by the world:
 * the nearest player and the distance to it (in lattice blocks, D130) and
 * the mobs that live at that spot (the world's biome and structures). The
 * spawned mob is exported to the world with size 2^k (8.1).
 *
 * Caps are per world, lattice and category (D132): the world mobs whose
 * home is lattice k count against vanilla's cap scaled by the lattice's
 * spawnable chunks, and they don't count against the world's own cap.
 */
public final class LatticeSpawner {
    /** Vanilla's 17 x 17 chunks around one player. */
    private static final int MAGIC = 289;
    /** Vanilla's spawning range around a player, in lattice blocks. */
    private static final double RANGE = 128.0D;
    private static final double MIN_DISTANCE = 24.0D;
    private static final int REFRESH_TICKS = 20;
    private static final MobCategory[] CATEGORIES = java.util.Arrays.stream(MobCategory.values()).filter(c -> c != MobCategory.MISC).toArray(MobCategory[]::new);

    /** Self-test: bodies standing in for players (a dedicated self-test server has none). */
    public static final List<Player> TEST_PLAYERS = new ArrayList<>();

    private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();
    /** The lattice level vanilla's spawner last asked the nearest player of (null: a normal level). */
    private static @Nullable LatticeLevel asked;

    private LatticeSpawner() {
    }

    /** A loaded lattice chunk with data, near a player. */
    public record Spot(LatticeLevel level, int chunkX, int chunkZ) {
    }

    private static final class State {
        long refreshed = Long.MIN_VALUE;
        /** Spots per lattice, index k - minLattice. */
        List<Spot>[] spots;
    }

    /** Whether mobs can be given the size of their lattice at all (else a 1/8 meadow would grow normal sheep). */
    public static boolean enabled() {
        return GulliverFrames.installed() || SelfTest.ENABLED;
    }

    /** MinecraftServer.tickChildren TAIL (no level is being ticked). */
    public static void tick(MinecraftServer server) {
        if (!enabled() || !gulliverblocks.GBConfig.INSTANCE.latticeSpawning) return;
        for (ServerLevel world : server.getAllLevels()) {
            if (!(world instanceof LatticeLevel)) {
                tickWorld(world);
                LatticeLife.tickWorld(world); // round 4: cats of lattice villages (D194)
            }
        }
    }

    /** One spawning pass over every lattice of a world; the number of mobs spawned. */
    public static int tickWorld(ServerLevel world) {
        List<Player> players = players(world);
        if (players.isEmpty() || !world.getGameRules().get(GameRules.SPAWN_MOBS)) return 0;
        LatticeWorld w = LatticeWorld.of(world);
        State st = STATES.computeIfAbsent(world, x -> new State());
        long now = world.getGameTime();
        if (st.spots == null || now - st.refreshed >= REFRESH_TICKS || now < st.refreshed) {
            st.spots = spots(w, players);
            st.refreshed = now;
        }
        boolean any = false;
        for (List<Spot> l : st.spots) any |= !l.isEmpty();
        if (!any) return 0;
        int[][] counts = counts(world, w);
        boolean enemies = world.getDifficulty() != Difficulty.PEACEFUL && world.getGameRules().get(GameRules.SPAWN_MONSTERS);
        boolean persistent = now % 400L == 0L;
        int spawned = 0;
        for (int i = 0; i < st.spots.length; i++) {
            List<Spot> list = st.spots[i];
            for (Spot s : list) {
                LevelChunk chunk = s.level().getChunkSource().getChunkNow(s.chunkX(), s.chunkZ());
                if (chunk == null) continue;
                for (MobCategory cat : CATEGORIES) {
                    if (!enemies && !cat.isFriendly() || cat.isPersistent() && !persistent) continue;
                    int room = cap(cat, list.size()) - counts[i][cat.ordinal()];
                    if (room <= 0) continue;
                    BlockPos start = randomPos(s.level(), chunk);
                    if (start == null) continue;
                    int n = spawnAt(s.level(), chunk, cat, start, room);
                    counts[i][cat.ordinal()] += n;
                    spawned += n;
                }
            }
        }
        return spawned;
    }

    /** Vanilla's cap for a category, scaled by the lattice's spawnable chunks; at least one while there is any (D132). */
    public static int cap(MobCategory category, int spawnableChunks) {
        return (category.getMaxInstancesPerChunk() * spawnableChunks + MAGIC - 1) / MAGIC;
    }

    /** The world mobs that count against lattice k's cap, per category ordinal. */
    public static int[] counts(ServerLevel world, int k) {
        LatticeWorld w = LatticeWorld.of(world);
        return k < w.minLattice() || k > w.maxLattice() ? new int[MobCategory.values().length] : counts(world, w)[k - w.minLattice()];
    }

    private static int[][] counts(ServerLevel world, LatticeWorld w) {
        int[][] out = new int[w.maxLattice() - w.minLattice() + 1][MobCategory.values().length];
        for (Entity e : world.getAllEntities()) {
            if (!(e instanceof Mob mob) || mob.isPersistenceRequired() || mob.requiresCustomPersistence()) continue;
            int k = Exporter.home(e);
            if (k == 0 || k < w.minLattice() || k > w.maxLattice()) continue;
            out[k - w.minLattice()][e.getType().getCategory().ordinal()]++;
        }
        return out;
    }

    /** The spawnable chunks of lattice k right now (loaded, with data, a player within 128 lattice blocks). */
    public static List<Spot> spots(ServerLevel world, int k) {
        LatticeWorld w = LatticeWorld.of(world);
        return k < w.minLattice() || k > w.maxLattice() ? List.of() : spots(w, players(world))[k - w.minLattice()];
    }

    @SuppressWarnings("unchecked")
    private static List<Spot>[] spots(LatticeWorld w, List<Player> players) {
        List<Spot>[] out = new List[w.maxLattice() - w.minLattice() + 1];
        for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
            List<Spot> list = new ArrayList<>();
            out[k - w.minLattice()] = list;
            if (k == 0) continue;
            List<LatticeLevel> levels = k < 0 ? w.tiles(k) : w.lattice(k) == null ? List.of() : List.of(w.lattice(k));
            for (LatticeLevel l : levels) {
                double s = l.scale(), range = RANGE * s;
                for (LongIterator it = l.index().chunks().iterator(); it.hasNext(); ) {
                    long packed = it.nextLong();
                    int cx = ChunkPos.getX(packed), cz = ChunkPos.getZ(packed);
                    if (l.isBandChunk(cx, cz)) continue;
                    double wx = (l.toAbsChunkX(cx) * 16.0D + 8.0D) * s, wz = (l.toAbsChunkZ(cz) * 16.0D + 8.0D) * s;
                    boolean near = false;
                    for (Player p : players) {
                        double dx = p.getX() - wx, dz = p.getZ() - wz;
                        if (dx * dx + dz * dz <= range * range) {
                            near = true;
                            break;
                        }
                    }
                    if (near && l.getChunkSource().getChunkNow(cx, cz) != null) list.add(new Spot(l, cx, cz));
                }
            }
        }
        return out;
    }

    /** Vanilla's random start (any column of the chunk), with y between the lowest content and the surface (D133). */
    private static @Nullable BlockPos randomPos(LatticeLevel l, LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int lowest = -1;
        for (int i = 0; i < sections.length; i++) {
            if (!sections[i].hasOnlyAir()) {
                lowest = i;
                break;
            }
        }
        if (lowest < 0) return null;
        int x = chunk.getPos().getMinBlockX() + l.getRandom().nextInt(16), z = chunk.getPos().getMinBlockZ() + l.getRandom().nextInt(16);
        int bottom = chunk.getSectionYFromSectionIndex(lowest) << 4;
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
        if (top < bottom) return null;
        return new BlockPos(x, Mth.randomBetweenInclusive(l.getRandom(), bottom, top), z);
    }

    /**
     * One vanilla spawn attempt (up to three packs) of a category around a
     * start position of a lattice level; at most {@code room} mobs. Returns
     * how many were spawned (and exported to the world).
     */
    public static int spawnAt(LatticeLevel l, ChunkAccess chunk, MobCategory category, BlockPos start, int room) {
        int[] n = {0};
        NaturalSpawner.spawnCategoryForPosition(category, l, chunk, start,
                //#if MC >= 26.3
                (type, level, pos, c) -> n[0] < room && allowed(l, type, pos), (mob, c) -> n[0]++);
                //#else
                //$$ (type, pos, c) -> n[0] < room && allowed(l, type, pos), (mob, c) -> n[0]++);
                //#endif
        return n[0];
    }

    /** What vanilla's checks in the lattice don't cover. */
    private static boolean allowed(LatticeLevel l, EntityType<?> type, BlockPos pos) {
        // the place is the lattice's own: the mob stands on, or is in, a real block of this lattice (D131)
        if (!own(l, pos) && !own(l, pos.below())) return false;
        ServerLevel world = l.parent();
        Vec3 at = ScaleFrame.toWorld(l, new Vec3(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D));
        if (!world.isPositionEntityTicking(BlockPos.containing(at))) return false;
        // nothing is spawned only to vanish at once: a lattice's mobs despawn by distances in lattice blocks (round 4, D191)
        Player nearest = nearest(world, at);
        double despawn = type.getCategory().getDespawnDistance() * l.scale();
        if (nearest != null && !type.canSpawnFarFromPlayer() && nearest.distanceToSqr(at) > despawn * despawn) return false;
        // the world's spawn point, 24 lattice blocks around it
        //#if MC >= 1.21.2
        LevelData.RespawnData respawn = world.getRespawnData();
        double keep = MIN_DISTANCE * l.scale();
        if (respawn.dimension() == world.dimension() && Vec3.atBottomCenterOf(respawn.pos()).distanceToSqr(at) < keep * keep) return false;
        //#else
        //$$ // before 1.21.9 every level's spawn point is the overworld's shared one, and vanilla keeps away from it in every level
        //$$ double keep = MIN_DISTANCE * l.scale();
        //$$ if (Vec3.atBottomCenterOf(world.getSharedSpawnPos()).distanceToSqr(at) < keep * keep) return false;
        //#endif
        return free(l, type.getSpawnAABB(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D));
    }

    static boolean own(LatticeLevel l, BlockPos pos) {
        if (!l.index().has(pos.getX() >> 4, pos.getZ() >> 4) || l.isOutsideBuildHeight(pos)) return false;
        BlockState st = l.rawState(pos);
        return !st.isAir() && !LatticeMarkerBlock.is(st);
    }

    /** Whether a box of a lattice level is free of blocks in the view (covers of coarser content collide as their slices). */
    public static boolean free(LatticeLevel l, AABB box) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX + 1e-7); x <= Mth.floor(box.maxX - 1e-7); x++)
            for (int y = Mth.floor(box.minY + 1e-7); y <= Mth.floor(box.maxY - 1e-7); y++)
                for (int z = Mth.floor(box.minZ + 1e-7); z <= Mth.floor(box.maxZ - 1e-7); z++) {
                    p.set(x, y, z);
                    BlockState st = l.viewState(p);
                    if (st.isAir()) continue;
                    VoxelShape shape = st.getCollisionShape(l, p);
                    if (shape.isEmpty()) continue;
                    for (AABB b : shape.toAabbs()) if (b.move(x, y, z).intersects(box)) return false;
                }
        return true;
    }

    // ------------------------------------------------------------------ proximity, answered by the world

    /** The players that count for spawning in a world (no spectators). */
    public static List<Player> players(ServerLevel world) {
        List<Player> out = new ArrayList<>();
        for (Player p : world.players()) if (!p.isSpectator()) out.add(p);
        for (Player p : TEST_PLAYERS) if (p.level() == world) out.add(p);
        return out;
    }

    private static @Nullable Player nearest(ServerLevel world, Vec3 at) {
        Player best = null;
        double d = Double.MAX_VALUE;
        for (Player p : players(world)) {
            double dd = p.distanceToSqr(at);
            if (dd < d) {
                d = dd;
                best = p;
            }
        }
        return best;
    }

    /** Vanilla's spawner asks a level for the nearest player: a lattice level answers with the world's (MixinNaturalSpawnerP7). */
    public static @Nullable Player nearestPlayer(ServerLevel level, double x, double y, double z, double range, boolean noCreative) {
        if (!(level instanceof LatticeLevel l)) {
            asked = null;
            return level.getNearestPlayer(x, y, z, range, noCreative);
        }
        asked = l;
        return nearest(l.parent(), ScaleFrame.toWorld(l, new Vec3(x, y, z)));
    }

    /** ... and the distance to that player is the world distance in lattice blocks (D130). */
    public static double distanceSqr(Player player, double x, double y, double z) {
        LatticeLevel l = asked;
        if (l == null) return player.distanceToSqr(x, y, z);
        double s = l.scale();
        return player.distanceToSqr(ScaleFrame.toWorld(l, new Vec3(x, y, z))) / (s * s);
    }
}
