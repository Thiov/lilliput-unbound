package gulliverblocks.client;

import gulliverblocks.network.ProjectilePayloads;
import net.minecraft.client.Minecraft;
//#if MC >= 1.21.2
import net.minecraft.client.multiplayer.ClientExplosionTracker;
//#else
//$$
//#endif
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.Particle;
//#if MC >= 1.21.2
import net.minecraft.core.particles.ExplosionParticleInfo;
//#else
//$$
//#endif
//#if MC >= 1.21.2
import net.minecraft.util.random.WeightedList;
//#else
//$$
//#endif
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Effects of a scaled source drawn at its size on the client (round 7, D379): explosions, firework bursts, potion
 * splashes and lingering clouds.
 *
 * <p>While an effect of size s is being made ({@link #begin}), every particle that enters the particle engine is
 * taken into the effect's frame: its offset from the effect's anchor and its velocity (and gravity) times s, its size
 * times s (MixinParticleEngineScaleR5 for {@code createParticle}, here for particles added directly). Such a particle
 * keeps s, and what it makes in its own tick (an explosion emitter's puffs, a firework's sparks and their trails) is
 * taken into a frame anchored at it. Explosion block particles, which vanilla spreads over the (already scaled) radius
 * in the next ticks, run in a tracker of their own size. Client thread only.
 */
public final class ScaledParticles {
    private ScaledParticles() {}

    /** A particle's own effect size (MixinParticleScaledR7E). */
    public interface Tree {
        float gb$r7eTree();

        Vec3 gb$r7ePos();

        /** Takes the particle into an effect of size s: anchor {@code from} moves to {@code to}, offsets, speeds, gravity x s. */
        void gb$r7eAdopt(float s, boolean remap, double fx, double fy, double fz, double tx, double ty, double tz, boolean resize);
    }

    private record Frame(float scale, boolean remap, double fx, double fy, double fz, double tx, double ty, double tz, float before) {}

    private static final Frame[] STACK = new Frame[16];
    private static int depth;
    /** Inside {@code ParticleEngine.createParticle}: its own hook sizes the particle. */
    private static int creating;

    /**
     * Particles made from here until {@link #end} belong to an effect of size s; with {@code remap}, positions are
     * mapped from anchor {@code from} (where vanilla centres the effect) to {@code to} (where the effect is).
     */
    public static void begin(float s, boolean remap, Vec3 from, Vec3 to) {
        if (depth < STACK.length) STACK[depth] = new Frame(s, remap, from.x, from.y, from.z, to.x, to.y, to.z, ClientLatticeLevel.particleScale);
        depth++;
        ClientLatticeLevel.particleScale = s;
    }

    public static void end() {
        if (depth == 0) return;
        depth--;
        if (depth < STACK.length) ClientLatticeLevel.particleScale = STACK[depth].before();
    }

    private static Frame top() {
        return depth > 0 && depth <= STACK.length ? STACK[depth - 1] : null;
    }

    public static void creating(boolean in) {
        creating = Math.max(0, creating + (in ? 1 : -1));
    }

    /** ParticleEngine.add: a particle made inside an effect is taken into it. */
    public static void adopt(Particle p) {
        Frame f = top();
        if (f == null || f.scale() == 1.0F) return;
        ((Tree) p).gb$r7eAdopt(f.scale(), f.remap(), f.fx(), f.fy(), f.fz(), f.tx(), f.ty(), f.tz(), creating == 0);
    }

    /** Around a particle's tick: what a scaled particle makes is anchored at it. True when a frame was opened. */
    public static boolean enter(Particle p) {
        Tree t = (Tree) p;
        float s = t.gb$r7eTree();
        if (s == 1.0F) return false;
        Vec3 at = t.gb$r7ePos();
        begin(s, true, at, at);
        return true;
    }

    public static void exit(Particle p) {
        if (((Tree) p).gb$r7eTree() != 1.0F) end();
    }

    // ------------------------------------------------------------------ the server's payload

    /** A scaled explosion or potion splash (ProjectilePayloads.Effect): vanilla's handling inside an effect of its size. */
    static void onEffect(ProjectilePayloads.Effect p) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        float s = (float) Math.scalb(1.0D, p.lattice());
        Vec3 to = new Vec3(p.x(), p.y(), p.z());
        if (p.explosion() != null) {
            //#if MC >= 1.21.2
            begin(s, true, p.explosion().center(), p.explosion().center());
            //#else
            //$$ Vec3 c = new Vec3(p.explosion().getX(), p.explosion().getY(), p.explosion().getZ());
            //$$ begin(s, true, c, c);
            //#endif
            try {
                connection.handleExplosion(p.explosion());
            } finally {
                end();
            }
        } else if (p.event() != null) {
            begin(s, true, Vec3.atBottomCenterOf(p.event().getPos()), to);
            try {
                connection.handleLevelEvent(p.event());
            } finally {
                end();
            }
        }
    }

    //#if MC >= 1.21.2
    // ------------------------------------------------------------------ explosion block particles

    /** One tracker per size: vanilla's tracker mixes the block particles of all explosions of a tick. */
    private static final Map<Float, ClientExplosionTracker> TRACKERS = new java.util.HashMap<>();
    private static final Set<ClientExplosionTracker> OWN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean ticking;

    /** ClientExplosionTracker.track inside a scaled effect: the explosion goes to the tracker of its size. True when taken. */
    public static boolean track(ClientExplosionTracker tracker, Vec3 center, float radius, int blockCount, WeightedList<ExplosionParticleInfo> blockParticles) {
        Frame f = top();
        if (f == null || f.scale() == 1.0F || OWN.contains(tracker)) return false;
        ClientExplosionTracker own = TRACKERS.computeIfAbsent(f.scale(), s -> {
            ClientExplosionTracker t = new ClientExplosionTracker();
            OWN.add(t);
            return t;
        });
        own.track(center, radius, blockCount, blockParticles);
        return true;
    }

    /** After the world's tracker ticked: the scaled ones, each inside an effect of its size (positions are already right). */
    public static void tickTrackers(ClientExplosionTracker tracker, ClientLevel level) {
        if (ticking || OWN.contains(tracker) || TRACKERS.isEmpty()) return;
        ticking = true;
        try {
            for (Map.Entry<Float, ClientExplosionTracker> e : TRACKERS.entrySet()) {
                begin(e.getKey(), false, Vec3.ZERO, Vec3.ZERO);
                try {
                    e.getValue().tick(level);
                } finally {
                    end();
                }
            }
        } finally {
            ticking = false;
        }
    }
    //#endif
}
