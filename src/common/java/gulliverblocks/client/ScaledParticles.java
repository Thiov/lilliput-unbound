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
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Effects of a scaled source drawn at its size on the client (round 7, D379): explosions, firework bursts, potion
 * splashes and lingering clouds.
 *
 * <p>While an effect of size s is being made ({@link #begin}), every particle that enters the particle engine is
 * taken into the effect's frame: its offset from the effect's anchor and its size times s. Its speed and gravity stay
 * the frame's numbers (vanilla's): what it moves by each tick is times s (MixinParticleMoveR13), so everything vanilla
 * adds to the speed in a tick keeps its proportion. Such a particle keeps s, and what it makes in its own tick (an
 * explosion emitter's puffs, a firework's sparks and their trails) is taken into a frame anchored at it. Explosion block
 * particles, which vanilla spreads over the (already scaled) radius in the next ticks, run in a tracker of their own
 * size. Client thread only.
 *
 * <p>Round 13 (D530): the particles of lattice blocks (D287, D325) and of scaled projectiles are such effects too, each
 * particle anchored where it is made ({@link #beginOwn}): the drop a 1/8 drop lets go, its splash and the smoke of a
 * 1/8 lava ember are 1/8, and a 1/8 ember jumps an eighth as high.
 */
public final class ScaledParticles {
    private ScaledParticles() {}

    /** A particle's own effect size (MixinParticleScaledR7E). */
    public interface Tree {
        float gb$r7eTree();

        Vec3 gb$r7ePos();

        /** Takes the particle into an effect of size s: anchor {@code from} moves to {@code to}, offsets and size x s. */
        void gb$r7eAdopt(float s, double fx, double fy, double fz, double tx, double ty, double tz);
    }

    /**
     * One open effect. Positions are mapped from {@code from} to {@code to}, or about the {@code maker}'s position when
     * the particle is made; without either ({@code own}) each particle is anchored where it is made. {@code worldSpeed}:
     * the speeds handed to the engine are in world units already.
     */
    private record Frame(float scale, @Nullable Vec3 from, @Nullable Vec3 to, @Nullable Particle maker, boolean own, boolean worldSpeed) {}

    private static final Frame[] STACK = new Frame[16];
    private static int depth;
    /** Inside {@code ParticleEngine.createParticle}, and where that particle is made. */
    private static int creating;
    private static double atX, atY, atZ;
    /** Item check: every particle that enters the engine, after it was taken into its effect. */
    public static java.util.function.@Nullable Consumer<Particle> probe;

    /**
     * Particles made from here until {@link #end} belong to an effect of size s; with {@code remap}, positions are
     * mapped from anchor {@code from} (where vanilla centres the effect) to {@code to} (where the effect is).
     */
    public static void begin(float s, boolean remap, Vec3 from, Vec3 to) {
        push(new Frame(s, remap ? from : null, remap ? to : null, null, false, false));
    }

    /**
     * Particles made from here until {@link #end} are of size s, each anchored where it is made; with {@code worldSpeed}
     * the speeds handed over are in world units already (else in the frame's, as vanilla's blocks give them).
     */
    public static void beginOwn(float s, boolean worldSpeed) {
        push(new Frame(s, null, null, null, true, worldSpeed));
    }

    private static void push(Frame f) {
        if (depth < STACK.length) STACK[depth] = f;
        depth++;
    }

    public static void end() {
        if (depth > 0) depth--;
    }

    private static @Nullable Frame top() {
        return depth > 0 && depth <= STACK.length ? STACK[depth - 1] : null;
    }

    public static void creating(double x, double y, double z) {
        creating++;
        atX = x;
        atY = y;
        atZ = z;
    }

    public static void created() {
        creating = Math.max(0, creating - 1);
    }

    /** A speed handed to {@code ParticleEngine.createParticle}, in the open effect's units. */
    public static double speed(double v) {
        Frame f = top();
        return f == null || !f.worldSpeed() ? v : v / f.scale();
    }

    /** ParticleEngine.add: a particle made inside an effect is taken into it. */
    public static void adopt(Particle p) {
        Frame f = top();
        if (f != null && f.scale() != 1.0F) {
            Tree t = (Tree) p;
            Vec3 from = f.from(), to = f.to();
            if (f.maker() != null) from = to = ((Tree) f.maker()).gb$r7ePos();
            else if (f.own() && creating > 0) from = to = new Vec3(atX, atY, atZ);
            else if (from == null || to == null) from = to = t.gb$r7ePos();
            t.gb$r7eAdopt(f.scale(), from.x, from.y, from.z, to.x, to.y, to.z);
        }
        if (probe != null) probe.accept(p);
    }

    /** Around a particle's tick: what a scaled particle makes is anchored at it. */
    public static void enter(Particle p) {
        float s = ((Tree) p).gb$r7eTree();
        if (s != 1.0F) push(new Frame(s, null, null, p, false, false));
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
