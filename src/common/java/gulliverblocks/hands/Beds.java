package gulliverblocks.hands;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Beds and respawn points in lattices (DESIGN.md 9.5).
 *
 * A bed of lattice k is used with the player framed in its level, so
 * vanilla itself stores the respawn point as that level's dimension key
 * and the bed's position there: "a lattice position (dimension, k, pos)".
 * On respawn vanilla finds the bed and the place to stand in the lattice
 * level; {@link #respawn} maps that place into the world.
 *
 * A body that falls asleep in a lattice bed keeps vanilla's sleeping
 * position (a position of the lattice level); the level is remembered here
 * and vanilla's "is my bed still there" and "get up" run framed in it.
 */
public final class Beds {
    private static final Map<LivingEntity, LatticeLevel> SLEEPING = new WeakHashMap<>();

    private Beds() {}

    /** LivingEntity.startSleeping: a body lying down while framed sleeps in that lattice level. */
    public static void onStartSleeping(LivingEntity e) {
        ScaleFrame.State s = ScaleFrame.activeFrame(e);
        if (s != null && s.frameLevel() != null) SLEEPING.put(e, s.frameLevel());
        else SLEEPING.remove(e);
    }

    /** The lattice level of the bed this body sleeps in, or null (awake, or in a bed of the world). */
    public static @Nullable LatticeLevel sleepingIn(LivingEntity e) {
        return SLEEPING.isEmpty() ? null : SLEEPING.get(e);
    }

    /**
     * Frames a body sleeping in a lattice bed in that bed's level for a
     * piece of vanilla code about its bed; true when {@link #leave} must
     * follow.
     */
    public static boolean enter(LivingEntity e) {
        LatticeLevel l = sleepingIn(e);
        return l != null && ScaleFrame.enterIn(e, l);
    }

    public static void leave(LivingEntity e) {
        ScaleFrame.exit(e);
    }

    /** After LivingEntity.stopSleeping. */
    public static void onStopSleeping(LivingEntity e) {
        if (!SLEEPING.isEmpty()) SLEEPING.remove(e);
    }

    /**
     * ServerPlayer.findRespawnPositionAndUseSpawnBlock: a respawn point in
     * a lattice level becomes the mapped place in its world. The place is
     * where a body of the bed's lattice stands; a body of another size that
     * doesn't fit there is put on the ground above it.
     */
    public static TeleportTransition respawn(ServerPlayer p, TeleportTransition t) {
        if (!(t.newLevel() instanceof LatticeLevel l)) return t;
        ServerLevel world = l.parent();
        //#if MC >= 1.21.2
        Vec3 at = ScaleFrame.toWorld(l, t.position());
        //#else
        //$$ Vec3 at = ScaleFrame.toWorld(l, t.pos());
        //#endif
        if (Bodies.latticeFor(Bodies.size(p)) != l.lattice()) {
            double w = p.getBbWidth() * 0.5D;
            AABB box = new AABB(at.x - w, at.y, at.z - w, at.x + w, at.y + p.getBbHeight(), at.z + w);
            if (!world.noCollision(box)) {
                BlockPos top = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
                if (top.getY() > at.y) at = new Vec3(at.x, top.getY(), at.z);
            }
        }
        //#if MC >= 1.21.2
        return new TeleportTransition(world, at, t.deltaMovement(), t.yRot(), t.xRot(), t.missingRespawnBlock(), t.asPassenger(), t.relatives(),
                t.postTeleportTransition());
        //#else
        //$$ return new TeleportTransition(world, at, t.speed(), t.yRot(), t.xRot(), t.missingRespawnBlock(), t.postTeleportTransition());
        //#endif
    }
    //#if MC < 1.20.5
    //$$
    //$$ /** Where a player would respawn (null for the world spawn): the player list's own lookup, for the self-tests (D475). */
    //$$ public static @Nullable TeleportTransition respawnOf(ServerPlayer p) {
    //$$     ServerLevel level = p.level().getServer().getLevel(p.getRespawnDimension());
    //$$     if (level == null || p.getRespawnPosition() == null) return null;
    //$$     Vec3 at = net.minecraft.world.entity.player.Player.findRespawnPositionAndUseSpawnBlock(level, p.getRespawnPosition(), p.getRespawnAngle(), p.isRespawnForced(), false).orElse(null);
    //$$     return at == null ? null : respawn(p, new TeleportTransition(level, at, Vec3.ZERO, p.getRespawnAngle(), 0.0F, TeleportTransition.DO_NOTHING));
    //$$ }
    //#endif
}
