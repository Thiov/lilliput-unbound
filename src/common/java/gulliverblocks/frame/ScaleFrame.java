package gulliverblocks.frame;

import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.mixin.EntityFrameAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The Scale Frame (DESIGN.md 7): a body whose size matches lattice k != 0
 * runs its movement code as a size-1 body inside lattice k's level.
 *
 * Entering writes the frame values straight into the body's fields
 * (position and every length times 2^-k, mapped to the level holding the
 * body: the tile of a fine lattice), swaps the body's level for the
 * lattice level and its section callback for one that ignores moves. The
 * physics then run unmodified. Leaving converts everything back, puts the
 * real level and callback back and moves the body once through
 * {@link Entity#setPos}, so the world sees one ordinary move.
 *
 * Powers of two make the conversion exact, except for the tile offset of
 * fine lattices: a world coordinate can't hold every bit of a frame
 * coordinate there. The body's frame position is therefore kept between
 * frames and reused as long as the world position is the one the frame
 * wrote (D41), so the frame trajectory stays exactly vanilla's.
 *
 * Damage applied to a framed body (falls, cactus, suffocation, freezing)
 * is recorded and applied after the outermost frame ends, in world units,
 * and its game events are emitted in the world too (Appendix A "Deferred").
 */
public final class ScaleFrame {
    /** Hysteresis of frame selection (DESIGN.md 7.2): log2(size) must pass the midpoint by this much. */
    public static final double HYSTERESIS = 0.05D;

    /** The body whose frame is active (frames only open on the server thread, one body at a time). */
    private static @Nullable Entity current;

    private ScaleFrame() {}

    /** Per-body frame state, kept on the entity (MixinEntityFrame). */
    public static final class State {
        /** Lattice of the body's frame, 0 when it moves in the world. */
        int k;
        int depth;
        @Nullable LatticeLevel level;
        @Nullable Level world;
        EntityInLevelCallback callback = EntityInLevelCallback.NULL;
        FramedCallback framed;
        // world values saved on entry
        Vec3 wPos = Vec3.ZERO, wOld = Vec3.ZERO, wOldTick = Vec3.ZERO;
        BlockPos wBlock = BlockPos.ZERO;
        ChunkPos wChunk = ChunkPos.ZERO;
        Optional<BlockPos> wSupport = Optional.empty();
        // frame values on entry
        Vec3 fPos = Vec3.ZERO, fOld = Vec3.ZERO, fOldTick = Vec3.ZERO;
        // the precision carry (D41): the world position written by the last exit and the frame position it came from
        @Nullable Level carryWorld;
        @Nullable LatticeLevel carryLevel;
        Vec3 carryW = Vec3.ZERO, carryF = Vec3.ZERO;
        Optional<BlockPos> carrySupportW = Optional.empty(), carrySupportF = Optional.empty();
        final List<Runnable> deferred = new ArrayList<>(2);
        /** World points that must map to exact frame points and back (packet targets, D113): pairs of frame, world. */
        final List<Vec3> aliases = new ArrayList<>(0);
        /** The size factor the body's dimensions were last refreshed for (matter bodies, D110). */
        double dimsFactor = 1.0D;
        /** The lattice portal block the body last stood in, in its frame (P3 rest, D143): level and level position. */
        @Nullable LatticeLevel portalLevel;
        @Nullable BlockPos portalPos;

        /** The lattice the body's frame was in when it last moved (0 = the world). */
        public int lattice() {
            return k;
        }

        public boolean active() {
            return depth > 0;
        }

        /** The body's frame position at the end of its last frame (exact; the world position is rounded for fine tiles). */
        public Vec3 framePosition() {
            return carryF;
        }

        public @Nullable LatticeLevel frameLevel() {
            return level;
        }
    }

    /** Implemented by every entity (MixinEntityFrame). */
    public interface Body {
        @Nullable State gb$frame();

        State gb$frameOrCreate();
    }

    // ------------------------------------------------------------------ selection

    /** The lattice whose frame this body moves in now, with the hysteresis of 7.2. */
    static int select(Entity e, @Nullable State s) {
        // matter (D110): a non-living body exported from lattice k, or an item entity of scale k, moves in lattice k
        if (!(e instanceof LivingEntity) && Bodies.testSize(e) == null) {
            int m = Matter.lattice(e);
            if (m != 0) return clamp(e, m);
        }
        double size = Bodies.size(e);
        int current = s == null ? 0 : s.k;
        if (size == 1.0D && current == 0) return 0;
        // Gulliver bodies move in frames only when Gulliver reads residual sizes there (D48)
        if (!GulliverFrames.installed() && Bodies.testSize(e) == null) return 0;
        // Players resized by Gulliver stay unframed until the client predicts frames too: a server-only
        // frame made the client and the server disagree about every step (play-test 2026-12-08, D240)
        if (e instanceof net.minecraft.world.entity.player.Player && Bodies.testSize(e) == null) return 0;
        double l = Math.log(size) / Math.log(2.0D);
        if (Math.abs(l - current) <= 0.5D + HYSTERESIS) return current == 0 ? 0 : clamp(e, current);
        return clamp(e, Bodies.latticeFor(size));
    }

    private static int clamp(Entity e, int k) {
        if (!(e.level() instanceof ServerLevel sl) || sl instanceof LatticeLevel) return 0;
        LatticeWorld w = LatticeWorld.of(sl);
        return Math.max(w.minLattice(), Math.min(w.maxLattice(), k));
    }

    /** The lattice whose units a body lives in: its active frame's, else the one its next frame would be in (0 = the world). */
    public static int latticeOf(Entity e) {
        State s = ((Body) e).gb$frame();
        if (s != null && s.depth > 0) return s.k;
        return select(e, s);
    }

    /** The frame of a framed body, or null. */
    public static @Nullable State activeFrame(Entity e) {
        State s = ((Body) e).gb$frame();
        return s != null && s.depth > 0 ? s : null;
    }

    /** The body framed in this lattice level right now, or null. */
    public static @Nullable Entity framedIn(LatticeLevel l) {
        Entity e = current;
        return e != null && e.level() == l ? e : null;
    }

    /** The body whose frame is active right now, or null. */
    public static @Nullable Entity framedBody() {
        return current;
    }

    /** The body's frame state (lattice of its last frame, exact frame position), or null if it never had one. */
    public static @Nullable State state(Entity e) {
        return ((Body) e).gb$frame();
    }

    // ------------------------------------------------------------------ entering and leaving

    /**
     * Runs {@code physics} in the body's frame (or directly, when the body is
     * size 1 or already framed). DESIGN.md 7.3.
     */
    public static void run(Entity e, Runnable physics) {
        boolean framed = enter(e);
        try {
            physics.run();
        } finally {
            if (framed) exit(e);
        }
    }

    /** Enters the frame; true when the body is framed now (and {@link #exit} must follow). */
    public static boolean enter(Entity e) {
        Body b = (Body) e;
        State s = b.gb$frame();
        if (s != null && s.depth > 0) {
            s.depth++;
            return true;
        }
        int k = select(e, s);
        if (k == 0) {
            if (s != null) s.k = 0;
            return false;
        }
        if (!(e.level() instanceof ServerLevel world) || world instanceof LatticeLevel || e.isRemoved()) return false;
        if (e instanceof LivingEntity le && le.isDeadOrDying()) return false;
        LatticeWorld w = LatticeWorld.of(world);
        double inv = Math.scalb(1.0D, -k);
        LatticeLevel level = frameLevel(w, k, e.getX() * inv, e.getY() * inv, e.getZ() * inv);
        if (level == null) return false;
        return enterLevel(e, b, s, world, level, k);
    }

    /**
     * The level a body at this absolute lattice position is framed in: the
     * lattice's level or tile, and for a paged lattice (1/16, 1/32; D100) the
     * page holding the body's feet. A body above or below the pages is framed
     * in the top or bottom page, where it sees air like a body outside the
     * height of any other level (R4 range, D181).
     */
    private static @Nullable LatticeLevel frameLevel(LatticeWorld w, int k, double x, double y, double z) {
        int ax = (int) Math.floor(x), az = (int) Math.floor(z);
        gulliverblocks.lattice.LatticePages pages = w.pages(k);
        if (pages == null) return w.levelOrCreate(k, ax, az);
        int ay = Math.max(pages.absMin(), Math.min(pages.absMax() - 1, (int) Math.floor(y)));
        return w.levelOrCreate(k, ax, ay, az);
    }

    /**
     * Enters the frame of a given lattice level, whatever the body's size
     * (P4: mining, placing and using a block of that lattice, DESIGN.md 9).
     * True when framed now (and {@link #exit} must follow); false when the
     * body is already framed in another level, or can't be framed.
     */
    public static boolean enterIn(Entity e, LatticeLevel level) {
        Body b = (Body) e;
        State s = b.gb$frame();
        if (s != null && s.depth > 0) {
            if (s.level != level) return false;
            s.depth++;
            return true;
        }
        if (!(e.level() instanceof ServerLevel world) || world instanceof LatticeLevel || e.isRemoved()) return false;
        if (level.parent() != world) return false;
        return enterLevel(e, b, s, world, level, level.lattice());
    }

    private static boolean enterLevel(Entity e, Body b, @Nullable State s, ServerLevel world, LatticeLevel level, int k) {
        double inv = Math.scalb(1.0D, -k);
        if (s == null) s = b.gb$frameOrCreate();
        s.k = k;
        s.depth = 1;
        s.level = level;
        s.world = world;
        EntityFrameAccessor a = (EntityFrameAccessor) e;

        // 1. save the world values
        s.wPos = e.position();
        s.wOld = new Vec3(e.xo, e.yo, e.zo);
        s.wOldTick = e.oldPosition();
        s.wBlock = e.blockPosition();
        s.wChunk = e.chunkPosition();
        s.wSupport = e.mainSupportingBlockPos;

        // 2. frame values straight into the fields
        boolean carry = s.carryWorld == world && s.carryLevel == level;
        s.fPos = carry && s.carryW.equals(s.wPos) ? s.carryF : aliasToFrame(s, level, s.wPos);
        s.fOld = carry && s.carryW.equals(s.wOld) ? s.carryF : aliasToFrame(s, level, s.wOld);
        s.fOldTick = carry && s.carryW.equals(s.wOldTick) ? s.carryF : aliasToFrame(s, level, s.wOldTick);
        a.gb$setPosition(s.fPos);
        BlockPos fb = BlockPos.containing(s.fPos);
        a.gb$setBlockPosition(fb);
        a.gb$setChunkPosition(ChunkPos.containing(fb));
        e.xo = s.fOld.x;
        e.yo = s.fOld.y;
        e.zo = s.fOld.z;
        e.xOld = s.fOldTick.x;
        e.yOld = s.fOldTick.y;
        e.zOld = s.fOldTick.z;
        a.gb$setDeltaMovement(a.gb$deltaMovement().scale(inv));
        EntityDimensions dims = scale(a.gb$dimensions(), (float) inv);
        a.gb$setDimensions(dims);
        a.gb$setEyeHeight(a.gb$eyeHeight() * (float) inv);
        a.gb$setBb(dims.makeBoundingBox(s.fPos));
        e.fallDistance *= inv;
        e.moveDist *= (float) inv;
        e.flyDist *= (float) inv;
        a.gb$setNextStep(a.gb$nextStep() * (float) inv);
        Vec3 known = a.gb$lastKnownPosition();
        if (known != null) a.gb$setLastKnownPosition(carry && s.carryW.equals(known) ? s.carryF : toFrame(level, known));
        a.gb$setLastKnownSpeed(a.gb$lastKnownSpeed().scale(inv));
        e.mainSupportingBlockPos = carry && s.carrySupportW.equals(s.wSupport) ? s.carrySupportF : Optional.empty();
        a.gb$setInBlockState(null);

        // 3. the level is the lattice's for the duration of the frame
        s.callback = a.gb$levelCallback();
        if (s.framed == null) s.framed = new FramedCallback(e);
        s.framed.delegate = s.callback;
        a.gb$setLevelCallback(s.framed);
        a.gb$setLevel(level);
        current = e;
        return true;
    }

    /** Leaves the frame entered by the matching {@link #enter}. */
    public static void exit(Entity e) {
        State s = ((Body) e).gb$frame();
        if (s == null || s.depth == 0) return;
        if (--s.depth > 0) return;
        LatticeLevel level = s.level;
        Level world = s.world;
        EntityFrameAccessor a = (EntityFrameAccessor) e;
        double f = Math.scalb(1.0D, s.k);

        // 5. read back every changed field in world units
        Vec3 fPos = e.position();
        Vec3 fOld = new Vec3(e.xo, e.yo, e.zo);
        Vec3 fOldTick = e.oldPosition();
        Vec3 wPos = fPos.equals(s.fPos) ? s.wPos : aliasToWorld(s, level, fPos);
        Vec3 wOld = fOld.equals(s.fOld) ? s.wOld : aliasToWorld(s, level, fOld);
        Vec3 wOldTick = fOldTick.equals(s.fOldTick) ? s.wOldTick : aliasToWorld(s, level, fOldTick);
        a.gb$setLevel(world);
        if (current == e) current = null;
        // the section callback: back to the real one, unless the entity was removed meanwhile
        if (a.gb$levelCallback() == s.framed) a.gb$setLevelCallback(s.callback);
        s.framed.delegate = EntityInLevelCallback.NULL;
        EntityDimensions dims = scale(a.gb$dimensions(), (float) f);
        a.gb$setDimensions(dims);
        a.gb$setEyeHeight(a.gb$eyeHeight() * (float) f);
        a.gb$setPosition(s.wPos);
        a.gb$setBlockPosition(s.wBlock);
        a.gb$setChunkPosition(s.wChunk);
        e.setPos(wPos.x, wPos.y, wPos.z);
        e.xo = wOld.x;
        e.yo = wOld.y;
        e.zo = wOld.z;
        e.xOld = wOldTick.x;
        e.yOld = wOldTick.y;
        e.zOld = wOldTick.z;
        e.setDeltaMovement(a.gb$deltaMovement().scale(f));
        e.fallDistance *= f;
        e.moveDist *= (float) f;
        e.flyDist *= (float) f;
        a.gb$setNextStep(a.gb$nextStep() * (float) f);
        Vec3 known = a.gb$lastKnownPosition();
        if (known != null) a.gb$setLastKnownPosition(known.equals(fPos) ? wPos : toWorld(level, known));
        a.gb$setLastKnownSpeed(a.gb$lastKnownSpeed().scale(f));
        Optional<BlockPos> support = e.mainSupportingBlockPos;
        Optional<BlockPos> supportW = support.equals(s.carrySupportF) && s.carryLevel == level ? s.carrySupportW
                : support.map(p -> BlockPos.containing(toWorld(level, Vec3.atCenterOf(p))));
        e.mainSupportingBlockPos = supportW;
        a.gb$setInBlockState(null);
        s.carryWorld = world;
        s.carryLevel = level;
        s.carryW = wPos;
        s.carryF = fPos;
        s.carrySupportW = supportW;
        s.carrySupportF = support;

        // deferred damage, in world units
        if (!s.deferred.isEmpty()) {
            List<Runnable> run = new ArrayList<>(s.deferred);
            s.deferred.clear();
            for (Runnable r : run) r.run();
        }
    }

    /** Runs {@code outside} with the body back in world units (AI, entity pushing); the frame resumes afterwards. */
    public static void outside(Entity e, Runnable outside) {
        State s = ((Body) e).gb$frame();
        if (s == null || s.depth == 0) {
            outside.run();
            return;
        }
        int depth = s.depth;
        s.depth = 1;
        exit(e);
        try {
            outside.run();
        } finally {
            if (enter(e)) {
                State now = ((Body) e).gb$frame();
                if (now != null) now.depth = depth;
            }
        }
    }

    // ------------------------------------------------------------------ whole-tick bodies and packet moves (P3 gaps)

    /**
     * Enters the frame of a non-living body for its whole tick (items,
     * falling blocks, boats, minecarts; D111). A body whose size factor
     * changed since its dimensions were computed (an item entity given a
     * scaled stack, a body tagged with its home lattice) gets them
     * refreshed first, in the world.
     */
    public static boolean enterBody(Entity e) {
        State s = ((Body) e).gb$frame();
        if (s != null && s.depth > 0) {
            s.depth++;
            return true;
        }
        if (!(e.level() instanceof ServerLevel) || e.level() instanceof LatticeLevel) return false;
        double f = sizeFactor(e);
        if (f != (s == null ? 1.0D : s.dimsFactor)) {
            ((Body) e).gb$frameOrCreate().dimsFactor = f;
            e.refreshDimensions();
        }
        return enter(e);
    }

    /** What a body's vanilla dimensions are multiplied by in the world: its test size, or its matter size where Gulliver doesn't size it. */
    private static double sizeFactor(Entity e) {
        Double test = Bodies.testSize(e);
        if (test != null) return test;
        if (e instanceof LivingEntity) return 1.0D;
        int m = Matter.lattice(e);
        return m == 0 ? 1.0D : Math.scalb(1.0D, m) / Bodies.external(e);
    }

    /** Whether the body is in its level's entity sections (a connectionless self-test player is not). */
    public static boolean inWorld(Entity e) {
        EntityInLevelCallback c = ((EntityFrameAccessor) e).gb$levelCallback();
        if (c instanceof FramedCallback f) c = f.delegate;
        return c != EntityInLevelCallback.NULL;
    }

    /** Runs {@code r} in world units once the body's outermost frame has ended (now, when it isn't framed). */
    public static void afterFrame(Entity e, Runnable r) {
        State s = activeFrame(e);
        if (s == null) r.run();
        else s.deferred.add(r);
    }

    /**
     * Ties a frame point to a world point for this body: until
     * {@link #clearAliases}, entering and leaving map one to the other
     * exactly instead of rounding through the tile offset (a client's
     * position packet, the position a rejected move goes back to; D113).
     */
    public static void alias(Entity e, Vec3 frame, Vec3 world) {
        State s = ((Body) e).gb$frameOrCreate();
        s.aliases.add(frame);
        s.aliases.add(world);
    }

    public static void clearAliases(Entity e) {
        State s = ((Body) e).gb$frame();
        if (s != null) s.aliases.clear();
    }

    /** The world point of a frame point of a framed body: exact for the entry position and aliases. */
    public static Vec3 worldOf(Entity e, Vec3 frame) {
        State s = activeFrame(e);
        if (s == null || s.level == null) return frame;
        return frame.equals(s.fPos) ? s.wPos : aliasToWorld(s, s.level, frame);
    }

    /** The frame point of a world point of a framed body: exact for the entry position and aliases. */
    public static Vec3 frameOf(Entity e, Vec3 world) {
        State s = activeFrame(e);
        if (s == null || s.level == null) return world;
        return world.equals(s.wPos) ? s.fPos : aliasToFrame(s, s.level, world);
    }

    private static Vec3 aliasToFrame(State s, LatticeLevel level, Vec3 w) {
        for (int i = 0; i < s.aliases.size(); i += 2) if (s.aliases.get(i + 1).equals(w)) return s.aliases.get(i);
        return toFrame(level, w);
    }

    private static Vec3 aliasToWorld(State s, LatticeLevel level, Vec3 f) {
        for (int i = 0; i < s.aliases.size(); i += 2) if (s.aliases.get(i).equals(f)) return s.aliases.get(i + 1);
        return toWorld(level, f);
    }

    // ------------------------------------------------------------------ deferral

    /** Damage to a framed body: recorded, applied in the world when the frame ends. False when the body isn't framed. */
    public static boolean deferHurt(LivingEntity e, DamageSource source, float amount) {
        State s = activeFrame(e);
        if (s == null) return false;
        Level world = s.world;
        s.deferred.add(() -> {
            if (world instanceof ServerLevel sl && !e.isRemoved()) e.hurtServer(sl, source, amount);
        });
        return true;
    }

    /** A fall of a framed body: recorded, applied in world units (fall distance x 2^k) when the frame ends. */
    public static boolean deferFall(Entity e, double fallDistance, float multiplier, DamageSource source) {
        State s = activeFrame(e);
        if (s == null) return false;
        double world = fallDistance * Math.scalb(1.0D, s.k);
        s.deferred.add(() -> {
            if (e.isRemoved()) return;
            replayingFall = true;
            try {
                e.causeFallDamage(world, multiplier, source);
            } finally {
                replayingFall = false;
            }
        });
        return true;
    }

    private static boolean replayingFall;

    /**
     * Whether a deferred fall is being applied in world units right now. What
     * a body does to itself on a fall (a TNT minecart exploding) was decided
     * in its frame and must not run a second time (P3 rest, D141).
     */
    public static boolean replayingFall() {
        return replayingFall;
    }

    // ------------------------------------------------------------------ lattice portals (P3 rest, D143)

    /** A framed body stands in a portal block of its frame's level: remembered for the portal step, which runs in the world. */
    public static void recordPortal(Entity e, BlockPos framePos) {
        State s = activeFrame(e);
        if (s == null || s.level == null) return;
        s.portalLevel = s.level;
        s.portalPos = framePos.immutable();
    }

    /** The level of the lattice portal block the body last stood in, or null. */
    public static @Nullable LatticeLevel portalLevel(Entity e) {
        State s = ((Body) e).gb$frame();
        return s == null ? null : s.portalLevel;
    }

    public static @Nullable BlockPos portalPos(Entity e) {
        State s = ((Body) e).gb$frame();
        return s == null ? null : s.portalPos;
    }

    /** A game event of the framed body in its lattice level: also emitted in the world at the mapped position, after the frame. */
    public static void deferGameEvent(LatticeLevel l, Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {
        Entity e = framedIn(l);
        if (e == null || context.sourceEntity() != e) return;
        State s = activeFrame(e);
        if (s == null || !(s.world instanceof ServerLevel world)) return;
        Vec3 at = toWorld(l, pos);
        s.deferred.add(() -> world.gameEvent(event, at, context));
    }

    // ------------------------------------------------------------------ coordinates

    /** World point to the level coordinates of a lattice level (absolute lattice = world x 2^-k, then the tile/page offsets). */
    public static Vec3 toFrame(LatticeLevel l, Vec3 w) {
        int k = l.lattice();
        return new Vec3(Math.scalb(w.x, -k) - l.toAbsX(0), Math.scalb(w.y, -k) - l.geometry().yOffset(),
                Math.scalb(w.z, -k) - l.toAbsZ(0));
    }

    public static Vec3 toWorld(LatticeLevel l, Vec3 f) {
        int k = l.lattice();
        return new Vec3(Math.scalb(f.x + l.toAbsX(0), k), Math.scalb(f.y + l.geometry().yOffset(), k),
                Math.scalb(f.z + l.toAbsZ(0), k));
    }

    public static double toWorldX(LatticeLevel l, double x) {
        return Math.scalb(x + l.toAbsX(0), l.lattice());
    }

    public static double toWorldY(LatticeLevel l, double y) {
        return Math.scalb(y + l.geometry().yOffset(), l.lattice());
    }

    public static double toWorldZ(LatticeLevel l, double z) {
        return Math.scalb(z + l.toAbsZ(0), l.lattice());
    }

    public static double toFrameX(LatticeLevel l, double x) {
        return Math.scalb(x, -l.lattice()) - l.toAbsX(0);
    }

    public static double toFrameY(LatticeLevel l, double y) {
        return Math.scalb(y, -l.lattice()) - l.geometry().yOffset();
    }

    public static double toFrameZ(LatticeLevel l, double z) {
        return Math.scalb(z, -l.lattice()) - l.toAbsZ(0);
    }

    /**
     * Dimensions as a body has them: test bodies get real dimensions (their
     * test size, D44), matter bodies their lattice's (D110), framed bodies
     * their frame's. Null when unchanged.
     */
    public static @Nullable EntityDimensions bodyDimensions(Entity e, EntityDimensions d) {
        State s = ((Body) e).gb$frame();
        double size = sizeFactor(e);
        boolean framed = s != null && s.depth > 0;
        if (size == 1.0D && !framed) return null;
        float f = (float) size;
        if (framed) f *= (float) Math.scalb(1.0D, -s.k);
        return scale(d, f);
    }

    /** Dimensions times a power of two (exact), also for fixed dimensions. */
    public static EntityDimensions scale(EntityDimensions d, float s) {
        if (s == 1.0F) return d;
        return new EntityDimensions(d.width() * s, d.height() * s, d.eyeHeight() * s, d.attachments().scale(s, s, s), d.fixed());
    }

    /** While framed, the body's section callback drops moves (the exit moves it once) and passes removal on. */
    static final class FramedCallback implements EntityInLevelCallback {
        final Entity entity;
        EntityInLevelCallback delegate = EntityInLevelCallback.NULL;

        FramedCallback(Entity entity) {
            this.entity = entity;
        }

        @Override
        public void onMove() {
        }

        @Override
        public void onRemove(Entity.RemovalReason reason) {
            delegate.onRemove(reason);
        }
    }
}
