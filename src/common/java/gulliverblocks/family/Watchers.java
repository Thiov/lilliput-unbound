package gulliverblocks.family;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
//#if MC >= 1.20.5
import net.minecraft.world.level.block.entity.trialspawner.PlayerDetector;
//#endif
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Spawners, trial spawners and vaults of a lattice wake for the world's players (D351). They look for players in
 * their own level, and lattice levels have none, so they never activated. Here they see the world's players at the
 * mapped position, ranges in the block's own lattice units (a 1/8 spawner's 16 blocks are 2 world blocks, an 8x
 * spawner's 128); line of sight is the world's ray, which sees scaled blocks (6.8). The mobs they spawn are exported at
 * the block's scale (8.1) and stay tracked by the trial spawner in the world (same UUID, distance in lattice units).
 */
public final class Watchers {
    private Watchers() {}

    /** Self-test: players that aren't in the world's player list (connectionless ones) and still count. */
    public static final List<Player> testPlayers = new ArrayList<>();

    private static List<Player> candidates(ServerLevel world) {
        if (testPlayers.isEmpty()) return new ArrayList<>(world.players());
        List<Player> out = new ArrayList<>(world.players());
        for (Player p : testPlayers) if (p.level() == world && !out.contains(p)) out.add(p);
        return out;
    }

    private static Vec3 eye(Player p) {
        return ScaleFrame.worldOf(p, p.getEyePosition());
    }

    private static Vec3 feet(Player p) {
        return ScaleFrame.worldOf(p, p.position());
    }

    /** {@code EntityGetter.hasNearbyAlivePlayer} of a lattice level: vanilla's test on the world's players, in lattice units. */
    public static boolean nearbyAlivePlayer(LatticeLevel l, double x, double y, double z, double range) {
        Vec3 at = ScaleFrame.toWorld(l, new Vec3(x, y, z));
        double r = range * l.scale();
        for (Player p : candidates(l.parent())) {
            if (!EntitySelector.NO_SPECTATORS.test(p) || !EntitySelector.LIVING_ENTITY_STILL_ALIVE.test(p)) continue;
            if (range < 0.0D || feet(p).distanceToSqr(at) < r * r) return true;
        }
        return false;
    }

    //#if MC >= 1.20.5
    /**
     * {@code PlayerDetector.detect} for a trial spawner or vault of a lattice level: vanilla's three detectors (no
     * creative players, with creative players, sheep) on the world's bodies around the mapped block, range in lattice
     * units; a detector of a mod is asked in the world at the containing world block (its own range).
     */
    public static List<UUID> detect(PlayerDetector detector, LatticeLevel l, PlayerDetector.EntitySelector selector, BlockPos pos, double range,
                                    boolean lineOfSight) {
        ServerLevel world = l.parent();
        Vec3 center = ScaleFrame.toWorld(l, Vec3.atCenterOf(pos));
        double r = range * l.scale();
        double s = l.scale();
        Vec3 corner = ScaleFrame.toWorld(l, new Vec3(pos.getX(), pos.getY(), pos.getZ()));
        AABB cell = new AABB(corner.x, corner.y, corner.z, corner.x + s, corner.y + s, corner.z + s).inflate(1e-3D);
        List<UUID> out = new ArrayList<>();
        if (detector == PlayerDetector.SHEEP) {
            for (LivingEntity e : selector.getEntities(world, EntityTypes.SHEEP, new AABB(center, center).inflate(r), LivingEntity::isAlive)) {
                if (!lineOfSight || seen(world, cell, center, e.getEyePosition())) out.add(e.getUUID());
            }
            return out;
        }
        boolean creative = detector == PlayerDetector.INCLUDING_CREATIVE_PLAYERS;
        if (!creative && detector != PlayerDetector.NO_CREATIVE_PLAYERS) {
            return detector.detect(world, selector, BlockPos.containing(center), range, lineOfSight);
        }
        List<Player> found = selector == PlayerDetector.EntitySelector.SELECT_FROM_LEVEL ? candidates(world)
                : new ArrayList<>(selector.getPlayers(world, p -> true));
        for (Player p : found) {
            if (p.isSpectator() || !creative && p.isCreative()) continue;
            if (feet(p).distanceToSqr(center) >= r * r) continue;
            if (lineOfSight && !seen(world, cell, center, eye(p))) continue;
            out.add(p.getUUID());
        }
        return out;
    }
    //#endif

    /** Vanilla's line of sight from a body's eye to the block, through the world's ray (which sees scaled blocks). */
    private static boolean seen(ServerLevel world, AABB cell, Vec3 center, Vec3 eye) {
        BlockHitResult hit = world.clip(new ClipContext(eye, center, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.MISS) return true;
        if (cell.contains(hit.getLocation())) return true;
        return !(hit instanceof LatticeBlockHitResult) && hit.getBlockPos().equals(BlockPos.containing(center)) && cell.getXsize() >= 1.0D;
    }

    //#if MC >= 1.20.5
    /** {@code TrialSpawner.shouldMobBeUntracked} for a lattice trial spawner: its mob lives in the world (47 lattice blocks). */
    public static boolean untracked(LatticeLevel l, BlockPos pos, UUID id) {
        Entity e = l.parent().getEntity(id);
        if (e == null || !e.isAlive() || e.level() != l.parent()) return true;
        double r = 47.0D * l.scale();
        return e.position().distanceToSqr(ScaleFrame.toWorld(l, Vec3.atCenterOf(pos))) > r * r;
    }
    //#endif
}
