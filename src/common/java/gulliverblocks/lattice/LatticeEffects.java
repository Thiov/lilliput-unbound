package gulliverblocks.lattice;

import gulliverblocks.api.Bodies;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.network.EffectPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * What lattice levels make heard and seen (DESIGN.md 6.7; round 6, D320-D329). Lattice levels hold no players:
 * their sounds, particles and global events go to the world's players at the mapped position and at the
 * lattice's scale, measured from where each player really is (a player acting on a lattice block is framed in
 * it, its position in lattice units). Vanilla's broadcasts treat a framed player as being in its frame's world
 * (D326); game events cross between lattices and the world (D328).
 */
public final class LatticeEffects {
    private LatticeEffects() {}

    // ------------------------------------------------------------------ listeners

    /** Self-test: packets for connectionless listeners go here (self-test players have no connection). */
    public static @Nullable BiConsumer<ServerPlayer, Packet<?>> probe;
    /** Self-test: listeners that aren't in their world's player list (connectionless test players). */
    public static final List<ServerPlayer> TEST_LISTENERS = new ArrayList<>();

    /** The world a player is in: its frame's world while it is framed in a lattice level. */
    public static ServerLevel worldOf(ServerPlayer p) {
        return p.level() instanceof LatticeLevel l ? l.parent() : p.level();
    }

    /** Where a player really is in its world (its frame position mapped back while framed). */
    public static Vec3 positionOf(Entity p) {
        return ScaleFrame.worldOf(p, p.position());
    }

    static List<ServerPlayer> listeners(ServerLevel world) {
        if (TEST_LISTENERS.isEmpty()) return world.players();
        List<ServerPlayer> out = new ArrayList<>(world.players());
        for (ServerPlayer p : TEST_LISTENERS) if (worldOf(p) == world && !out.contains(p)) out.add(p);
        return out;
    }

    /** A self-test listener of this world by id, or null. */
    public static @Nullable ServerPlayer testListener(ServerLevel world, java.util.UUID id) {
        for (ServerPlayer p : TEST_LISTENERS) if (p.getUUID().equals(id) && worldOf(p) == world) return p;
        return null;
    }

    public static void send(ServerPlayer p, Packet<?> packet) {
        if (p.connection != null) p.connection.send(packet);
        else if (probe != null) probe.accept(p, packet);
    }

    // ------------------------------------------------------------------ the actor that predicts nothing (D324)

    private static @Nullable Entity unpredicted;

    /**
     * Runs an action of a player whose client predicts none of it (an item used on a lattice block, a scaled
     * bucket: D152, D273, D282): the effects vanilla sends to everyone "but the actor" (whose client would have
     * played them itself) go to the actor too, so it hears its axe strip, its hoe till and its bucket fill
     * exactly once.
     */
    public static <T> T unpredicted(ServerPlayer p, Supplier<T> action) {
        Entity was = unpredicted;
        unpredicted = p;
        try {
            return action.get();
        } finally {
            unpredicted = was;
        }
    }

    /** Whether a listener is left out of an effect vanilla sends to everyone except {@code except}. */
    public static boolean leftOut(Entity listener, @Nullable Entity except) {
        return listener == except && listener != unpredicted;
    }

    // ------------------------------------------------------------------ sounds (6.7, D288)

    /** Volume and pitch of a lattice-k sound for a listener: as big as the block is to it (D288). */
    private static double heard(LatticeLevel l, ServerPlayer p) {
        return l.scale() / Math.max(1.0E-3D, Bodies.size(p));
    }

    /** A sound at a lattice position: in the world at the mapped position, per listener at its size (D288). */
    public static void sound(LatticeLevel l, @Nullable Entity except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source,
                             float volume, float pitch, long seed) {
        double wx = ScaleFrame.toWorldX(l, x), wy = ScaleFrame.toWorldY(l, y), wz = ScaleFrame.toWorldZ(l, z);
        for (ServerPlayer p : listeners(l.parent())) {
            if (leftOut(p, except)) continue;
            double r = heard(l, p);
            float v = (float) (volume * r), pt = (float) (pitch / Math.sqrt(r));
            double range = sound.value().getRange(v);
            // a player acting on a lattice block is framed in it right now (Hands.framed): measure from its world position
            if (positionOf(p).distanceToSqr(wx, wy, wz) >= range * range) continue;
            ClientboundSoundPacket packet = new ClientboundSoundPacket(sound, source, wx, wy, wz, v, pt, seed);
            send(p, packet, pt, new EffectPayloads.Sound(packet, null));
        }
    }

    /**
     * Vanilla's client clamps every pitch to one octave down and up, which costs a 1/8 (x 2.83) or 8x (x 0.35) note block
     * its tune: such a sound goes as our payload, played at its real pitch (D532). All others are vanilla's packet.
     */
    private static void send(ServerPlayer p, Packet<?> packet, float pitch, EffectPayloads.Sound wide) {
        boolean vanilla = pitch >= 0.5F && pitch <= 2.0F;
        if (!vanilla) LatticeChunkTracker.deliver(p, wide);
        if (vanilla || p.connection == null) send(p, packet); // a connectionless self-test player sees both
    }

    /**
     * A sound that follows an entity, made in a lattice level (a framed body's): vanilla broadcast it in the
     * lattice dimension at the body's frame position (D326); it goes to the world's listeners around the body.
     */
    public static void entitySound(LatticeLevel l, @Nullable Entity except, Entity sourceEntity, Holder<SoundEvent> sound, SoundSource source,
                                   float volume, float pitch, long seed) {
        Vec3 at = sourceEntity.level() instanceof LatticeLevel in ? (ScaleFrame.activeFrame(sourceEntity) != null ? positionOf(sourceEntity)
                : ScaleFrame.toWorld(in, sourceEntity.position())) : sourceEntity.position();
        for (ServerPlayer p : listeners(l.parent())) {
            if (leftOut(p, except)) continue;
            double r = heard(l, p);
            float v = (float) (volume * r), pt = (float) (pitch / Math.sqrt(r));
            double range = sound.value().getRange(v);
            if (positionOf(p).distanceToSqr(at) >= range * range) continue;
            ClientboundSoundEntityPacket packet = new ClientboundSoundEntityPacket(sound, source, sourceEntity, v, pt, seed);
            send(p, packet, pt, new EffectPayloads.Sound(null, packet));
        }
    }

    /**
     * A global level event (a wither's spawn, an end portal opening) in a lattice level: vanilla's rule (at the
     * block within 32 blocks, else 32 blocks towards it) in the world, for every player where it really is.
     */
    public static void globalLevelEvent(LatticeLevel l, int type, BlockPos pos, int data) {
        Vec3 centre = ScaleFrame.toWorld(l, Vec3.atCenterOf(pos));
        for (ServerPlayer p : l.getServer().getPlayerList().getPlayers()) {
            Vec3 me = positionOf(p);
            Vec3 at;
            if (worldOf(p) == l.parent()) at = me.distanceToSqr(centre) < Mth.square(32) ? centre : me.add(centre.subtract(me).normalize().scale(32.0D));
            else at = me;
            send(p, new ClientboundLevelEventPacket(type, BlockPos.containing(at), data, true));
        }
    }

    // ------------------------------------------------------------------ particles (6.7, D325)

    /**
     * {@code ServerLevel.sendParticles} of a lattice level: to the world's players near the mapped position,
     * spread and speed in world units, drawn at the lattice's size. A vibration flying to a lattice block flies
     * to the world block holding it.
     */
    //#if MC >= 26.3
    public static int particles(LatticeLevel l, ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow, double x, double y, double z,
                                int count, double xDist, double yDist, double zDist, double xSpeed, double ySpeed, double zSpeed,
                                ClientboundLevelParticlesPacket.RandomizationType type) {
    //#else
    //$$ public static int particles(LatticeLevel l, ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow, double x, double y, double z,
    //$$                             int count, double xDist, double yDist, double zDist, double speed) {
    //#endif
        double s = l.scale();
        Vec3 at = ScaleFrame.toWorld(l, new Vec3(x, y, z));
        // count 0: the spread is the direction, times the speed; else the spread is spread and the speed speed
        double vs = count == 0 ? 1.0D : s;
        //#if MC >= 26.3
        ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(toWorld(l, particle), overrideLimiter, alwaysShow, at.x, at.y, at.z,
                (float) (xDist * s), (float) (yDist * s), (float) (zDist * s), (float) (xSpeed * vs), (float) (ySpeed * vs), (float) (zSpeed * vs),
                count, type);
        //#elif MC >= 1.21.2
        //$$ ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(toWorld(l, particle), overrideLimiter, alwaysShow, at.x, at.y, at.z,
        //$$         (float) (xDist * s), (float) (yDist * s), (float) (zDist * s), (float) (speed * vs), count);
        //#else
        //$$ // before 1.21.2 the packet has no "always show"
        //$$ ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(toWorld(l, particle), overrideLimiter, at.x, at.y, at.z,
        //$$         (float) (xDist * s), (float) (yDist * s), (float) (zDist * s), (float) (speed * vs), count);
        //#endif
        EffectPayloads.Particles payload = new EffectPayloads.Particles(l.lattice(), packet);
        double range = (overrideLimiter ? 512.0D : 32.0D) * Math.max(1.0D, s);
        int sent = 0;
        for (ServerPlayer p : listeners(l.parent())) {
            if (positionOf(p).distanceToSqr(at) >= range * range) continue;
            if (particleProbe != null && p.connection == null) particleProbe.accept(p, payload);
            else LatticeChunkTracker.deliver(p, payload);
            sent++;
        }
        return sent;
    }

    /** Self-test: particle payloads for connectionless listeners. */
    public static @Nullable BiConsumer<ServerPlayer, EffectPayloads.Particles> particleProbe;

    private static ParticleOptions toWorld(LatticeLevel l, ParticleOptions o) {
        if (o instanceof VibrationParticleOption v && v.getDestination() instanceof BlockPositionSource b)
            //#if MC >= 1.21.2
            return new VibrationParticleOption(new BlockPositionSource(BlockPos.containing(ScaleFrame.toWorld(l, Vec3.atCenterOf(b.pos())))),
                    v.getArrivalInTicks());
            //#else
            //$$ // the source's block position is private before 1.21.2: its position is the block's centre
            //$$ return new VibrationParticleOption(new BlockPositionSource(BlockPos.containing(ScaleFrame.toWorld(l, b.getPosition(l).orElseThrow()))),
            //$$         v.getArrivalInTicks());
            //#endif
        return o;
    }

    // ------------------------------------------------------------------ vanilla's broadcasts (D326)

    /**
     * {@code PlayerList.broadcast} while a body is framed or an unpredicted action runs: a framed player is in its
     * frame's world at its real position, so the world's effects of its own framed action reach it (a scaled lever
     * powering a world door) and broadcasts in a lattice dimension, which the lattice forwards itself, don't leak
     * to it at lattice coordinates. False leaves the broadcast to vanilla.
     */
    public static boolean broadcast(List<ServerPlayer> players, @Nullable Player except, double x, double y, double z, double range,
                                    ResourceKey<Level> dimension, Packet<?> packet) {
        if (ScaleFrame.framedBody() == null && unpredicted == null) return false;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (leftOut(p, except) || worldOf(p).dimension() != dimension) continue;
            if (positionOf(p).distanceToSqr(x, y, z) < range * range) send(p, packet);
        }
        return true;
    }

    // ------------------------------------------------------------------ game events (D328)

    /** The lattice level a game event crossing to the world came from (it isn't sent back there). */
    private static @Nullable LatticeLevel crossingFrom;
    /** Whether a world game event is being posted into a lattice level (it isn't sent back to the world). */
    private static boolean intoLattice;

    /** Self-test: game events that crossed (level they were posted in, event, position there). */
    public static java.util.function.@Nullable Consumer<String> gameEventProbe;

    public static boolean intoLattice() {
        return intoLattice;
    }

    /** Runs {@code r} (which emits a game event in the world) as an event that came from lattice level {@code l}. */
    public static void fromLattice(LatticeLevel l, Runnable r) {
        LatticeLevel was = crossingFrom;
        crossingFrom = l;
        try {
            r.run();
        } finally {
            crossingFrom = was;
        }
    }

    /**
     * A game event of a lattice level that no framed body emitted (a door opened by redstone, a container, a
     * jukebox): heard in the world at the mapped position (wardens, sculk, allays), and from there in the other
     * lattices. A framed body's own events cross after its frame (ScaleFrame.deferGameEvent).
     */
    public static void gameEventToWorld(LatticeLevel l, Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {
        Vec3 at = ScaleFrame.toWorld(l, pos);
        if (gameEventProbe != null) gameEventProbe.accept("world " + event.getRegisteredName() + " " + at);
        fromLattice(l, () -> l.parent().gameEvent(event, at, context));
    }

    /**
     * A game event of the world: also heard in every lattice level holding its position (lattice sculk sensors
     * hear what happens around them at their own scale), but the one it came from.
     */
    public static void gameEventToLattices(ServerLevel world, Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {
        if (intoLattice || world instanceof LatticeLevel) return;
        LatticeWorld w = LatticeWorld.existing(world);
        if (w == null) return;
        for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
            if (k == 0) continue;
            double inv = Math.scalb(1.0D, -k);
            LatticeLevel l = w.tileAt(k, Mth.floor(pos.x * inv), Mth.floor(pos.y * inv), Mth.floor(pos.z * inv));
            if (l == null || l == crossingFrom) continue;
            Vec3 at = ScaleFrame.toFrame(l, pos);
            if (gameEventProbe != null) gameEventProbe.accept("lattice " + k + " " + event.getRegisteredName() + " " + at);
            intoLattice = true;
            try {
                l.postGameEvent(event, at, context);
            } finally {
                intoLattice = false;
            }
        }
    }
}
