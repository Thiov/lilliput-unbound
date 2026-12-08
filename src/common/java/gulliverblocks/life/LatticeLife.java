package gulliverblocks.life;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Life at a lattice's scale beyond natural spawning and the POI bridge
 * (round 4). A mob whose home is lattice k despawns by vanilla's distances
 * counted in its own blocks, as it was spawned by them (D191, D130). Of
 * vanilla's custom spawners the one bound to a place runs per lattice: a
 * lattice village with enough claimed beds gets cats of its size (D194);
 * the ones bound to a player stay the world's.
 */
public final class LatticeLife {
    /** Vanilla's CatSpawner: one attempt every 1200 ticks. */
    private static final int CAT_DELAY = 1200;
    private static final Map<ServerLevel, int[]> CAT_TIMERS = new WeakHashMap<>();

    private LatticeLife() {
    }

    // ------------------------------------------------------------------ despawn distances (D191)

    /**
     * Mob.checkDespawn: the squared distance to the nearest player as the mob
     * counts it. A mob exported from lattice k (its home, 8.2) counts in
     * lattice blocks: vanilla's 128 (gone at once) and 32 (may vanish when
     * idle) are 16 and 4 world blocks at 1/8, 256 and 64 at 2x.
     */
    public static double despawnDistanceSqr(Mob mob, double worldDistanceSqr) {
        int k = Exporter.home(mob);
        return k == 0 ? worldDistanceSqr : Math.scalb(worldDistanceSqr, -2 * k);
    }

    /** Mob.checkDespawn: the nearest player; in the self-test (a server without players) the nearest stand-in. */
    public static @Nullable Entity despawnPlayer(Mob mob, @Nullable Entity found) {
        if (found != null || LatticeSpawner.TEST_PLAYERS.isEmpty()) return found;
        Player best = null;
        double d = Double.MAX_VALUE;
        for (Player p : LatticeSpawner.TEST_PLAYERS) {
            if (p.level() != mob.level()) continue;
            double dd = p.distanceToSqr(mob);
            if (dd < d) {
                d = dd;
                best = p;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ cats of lattice villages (D194)

    /** Once a tick per world with players (from LatticeSpawner.tick): vanilla's cat spawner, in every lattice around a random player. */
    static void tickWorld(ServerLevel world) {
        List<Player> players = LatticeSpawner.players(world);
        if (players.isEmpty() || !world.getGameRules().get(GameRules.SPAWN_MOBS)) return;
        int[] timer = CAT_TIMERS.computeIfAbsent(world, x -> new int[1]);
        if (--timer[0] > 0) return;
        timer[0] = CAT_DELAY;
        RandomSource random = world.getRandom();
        Player player = players.get(random.nextInt(players.size()));
        LatticeWorld w = LatticeWorld.of(world);
        for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
            if (k == 0) continue;
            double s = Math.scalb(1.0D, k);
            LatticeLevel l = k < 0 ? w.tileAt(k, Mth.floor(player.getX() / s), Mth.floor(player.getZ() / s)) : w.lattice(k);
            if (l == null) continue;
            // vanilla's offsets, 8..31 blocks on each axis, in lattice blocks
            int dx = (8 + random.nextInt(24)) * (random.nextBoolean() ? -1 : 1), dz = (8 + random.nextInt(24)) * (random.nextBoolean() ? -1 : 1);
            Vec3 frame = ScaleFrame.toFrame(l, player.position());
            cat(l, Mth.floor(frame.x) + dx, Mth.floor(frame.z) + dz);
        }
    }

    /**
     * Vanilla's village cat for one column of a lattice level: on top of the
     * lattice's own blocks there (a player is not at the lattice's scale, so
     * its y names no row), near a village of the lattice with more than four
     * claimed beds within 48 lattice blocks and fewer than five cats of this
     * lattice around. The cat is exported to the world at the lattice's size.
     */
    public static boolean cat(LatticeLevel l, int x, int z) {
        if (l.isBand(x, z) || !l.index().has(x >> 4, z >> 4)) return false;
        LevelChunk chunk = l.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return false;
        BlockPos at = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1, z);
        if (!LatticeSpawner.own(l, at.below()) || !SpawnPlacements.isSpawnPositionOk(EntityTypes.CAT, l, at)) return false;
        if (!l.isCloseToVillage(at, 2)) return false;
        if (l.getPoiManager().getCountInRange(p -> p.is(PoiTypes.HOME), at, 48, PoiManager.Occupancy.IS_OCCUPIED) <= 4L) return false;
        Vec3 centre = ScaleFrame.toWorld(l, Vec3.atCenterOf(at));
        double s = l.scale();
        int k = l.lattice();
        List<Cat> cats = l.parent().getEntitiesOfClass(Cat.class, new AABB(centre, centre).inflate(48.0D * s, 8.0D * s, 48.0D * s), c -> Exporter.home(c) == k);
        if (cats.size() >= 5) return false;
        Cat cat = EntityTypes.CAT.create(l, EntitySpawnReason.NATURAL);
        if (cat == null) return false;
        cat.snapTo(at, 0.0F, 0.0F);
        cat.finalizeSpawn(l, l.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
        l.addFreshEntityWithPassengers(cat);
        return true;
    }
}
