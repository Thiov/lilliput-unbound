package gulliverblocks.life;

import gulliverblocks.matter.Exporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Life at a lattice's scale beyond spawning and the POI bridge (round 4,
 * D191): a mob whose home is lattice k despawns by vanilla's distances
 * counted in its own blocks, as it was spawned by them (D130).
 */
public final class LatticeLife {
    private LatticeLife() {
    }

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
}
