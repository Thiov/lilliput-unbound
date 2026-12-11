package gulliverblocks.projectile;

import gulliverblocks.network.ProjectilePayloads;
import gulliverblocks.platform.Services;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The size of each arrow stuck in a body (play-test 7, D406). Vanilla keeps only a count, and the client draws that
 * many arrows: a 1/8 arrow in a normal player was drawn as a normal one. The server remembers the lattice of every
 * arrow as it sticks (the arrow that hits is known while vanilla raises the count), in the order the client draws them,
 * and tells the players who see the body; vanilla's count stays the truth (the list is padded with normal arrows or cut
 * to it). Vanilla takes one arrow away at a time and the client then stops drawing its last one: the newest goes.
 */
public final class StuckArrows {
    private static final ThreadLocal<Integer> HITTING = new ThreadLocal<>();
    private static final Map<LivingEntity, ByteArrayList> STUCK = new WeakHashMap<>();

    private StuckArrows() {}

    /** An arrow's hit is being handled (MixinAbstractArrowStuckR9): an arrow that sticks now is of its lattice. */
    public static void hitting(Entity arrow) {
        HITTING.set(ProjectileScale.lattice(arrow));
    }

    public static void hitDone() {
        HITTING.remove();
    }

    /** Vanilla sets a body's arrow count from {@code was} to {@code now} (MixinLivingEntityStuckR9). */
    public static void onCount(LivingEntity body, int was, int now) {
        if (was == now || !(body.level() instanceof ServerLevel)) return;
        ByteArrayList l = STUCK.get(body);
        if (l == null) {
            Integer k = HITTING.get();
            if (now < was || k == null || k == 0) return; // only normal arrows so far: nothing to tell
            l = new ByteArrayList();
            STUCK.put(body, l);
        }
        while (l.size() < Math.max(0, was)) l.add(0, (byte) 0);
        while (l.size() > Math.max(0, was)) l.removeByte(l.size() - 1);
        Integer k = HITTING.get();
        while (l.size() < now) l.add((byte) (k == null ? 0 : (int) k));
        while (l.size() > Math.max(0, now)) l.removeByte(l.size() - 1);
        boolean scaled = false;
        for (int i = 0; i < l.size(); i++) scaled |= l.getByte(i) != 0;
        if (!scaled) STUCK.remove(body);
        send(body, scaled ? l.toByteArray() : new byte[0]);
    }

    private static void send(LivingEntity body, byte[] lattices) {
        if (!(body.level() instanceof ServerLevel level)) return;
        ProjectilePayloads.Stuck p = new ProjectilePayloads.Stuck(body.getId(), lattices);
        // every player whose view holds the body's chunk (vanilla has no public list of an entity's trackers; one that
        // starts tracking it later gets the list at pairing), and the body itself
        net.minecraft.world.level.ChunkPos at = body.chunkPosition();
        for (ServerPlayer player : level.players())
            if (player == body || player.getChunkTrackingView().contains(at)) sendTo(player, p);
    }

    private static void sendTo(ServerPlayer player, ProjectilePayloads.Stuck p) {
        if (player.connection != null && Services.platform().canSend(player, p)) Services.platform().sendToPlayer(player, p);
    }

    /** A player starts seeing a body (MixinServerEntityScaleR6P): the sizes of its stuck arrows, if any is scaled. */
    public static void pairing(ServerPlayer player, Entity e) {
        ByteArrayList l = e instanceof LivingEntity body ? STUCK.get(body) : null;
        if (l != null && !l.isEmpty()) sendTo(player, new ProjectilePayloads.Stuck(e.getId(), l.toByteArray()));
    }
}
