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

    /** The body whose frame is active on the server thread (one body at a time). */
    private static @Nullable Entity current;
    /** The body whose frame is active on the client thread: the local player, predicted (R5 frames, D250). */
    private static @Nullable Entity currentClient;
    /** The thread client frames open on (set by the first one); it reads {@link #currentClient}, every other thread {@link #current}. */
    private static volatile @Nullable Thread clientThread;

    /**
     * What the client supplies (R5 frames, D250): frames for the local
     * player over the client's lattice levels, with the server's rules.
     * Null on a dedicated server and until the client entrypoint ran.
     */
    public interface ClientHook {
        /** Whether this client body is framed at all: the local player, once the server said it frames players too (D252). */
        boolean predicts(Entity e);

        /** The server's enabled lattices (D253). */
        int minLattice(Entity e);

        int maxLattice(Entity e);

        /** The client level a body at this absolute lattice position is framed in, or null (then it moves unframed). */
        @Nullable Level frameLevel(Entity e, int k, double x, double y, double z);

        /**
         * Whether this client body is a vehicle the local player steers and the client moves in its frame, as the
         * server checks it (R7 entities, D380): a boat of a lattice, a Gulliver-sized living mount.
         */
        default boolean predictsVehicle(Entity e) {
            return false;
        }

        /** Whether this client body is framed for its fluid update only (R5 fluid frames, D274): the local player, when the server said so. */
        default boolean fluidOnly(Entity e) {
            return false;
        }
    }

    public static volatile @Nullable ClientHook client;

    /**
     * Whether the client of this server player predicts frames (R5 frames,
     * D252): a Gulliver-sized player is framed only then. Set by the
     * handshake ({@code network/FrameHandshake}).
     */
    public static java.util.function.Predicate<Entity> playerPredicts = e -> false;

    /**
     * The server bodies that keep their own movement in the world and are
     * framed for their fluid update only (R5 fluid frames, D274): the
     * Gulliver-sized players whose client does the same. Set by the
     * handshake ({@code network/FrameHandshake}).
     */
    public static java.util.function.Predicate<Entity> fluidOnly = e -> false;

    private ScaleFrame() {}

    /** Per-body frame state, kept on the entity (MixinEntityFrame). */
    public static final class State {
        /** Lattice of the body's frame, 0 when it moves in the world. */
        int k;
        int depth;
        /** Whether the active frame is a fluid frame (R5 fluid frames, D274), and the lattice of the body's last one (hysteresis). */
        boolean fluid;
        int fluidK;
        // what a fluid frame puts back as it was
        net.minecraft.world.phys.AABB wBb;
        EntityDimensions wDims;
        float wEye;
        Vec3 wDelta = Vec3.ZERO, fDelta = Vec3.ZERO;
        @Nullable Level level;
        @Nullable FrameSpace space;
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
        @Nullable Level carryLevel;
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

        /** The lattice the body's last fluid update ran in (R5 fluid frames, D274); 0 = it read the fluids of the level it moves in. */
        public int fluidLattice() {
            return fluidK;
        }

        /** The body's frame position at the end of its last frame (exact; the world position is rounded for fine tiles). */
        public Vec3 framePosition() {
            return carryF;
        }

        /** The server lattice level of the frame (null for a client frame). */
        public @Nullable LatticeLevel frameLevel() {
            return level instanceof LatticeLevel l ? l : null;
        }

        /** The frame's level on either side, as coordinates. */
        public @Nullable FrameSpace space() {
            return space;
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
            if (m != 0) return clamp(e, m, false);
        }
        double size = Bodies.size(e);
        int current = s == null ? 0 : s.k;
        if (size == 1.0D && current == 0) return 0;
        // Gulliver bodies move in frames only when Gulliver reads residual sizes there (D48)
        if (!GulliverFrames.installed() && Bodies.testSize(e) == null) return 0;
        // A creature Gulliver carries, or a body carrying one, isn't framed (owner, play-test 5: picking up smaller
        // mobs did nothing). Gulliver checks a carried creature from its own tick by finding its carrier in the
        // creature's level, and the carrier finds what it carries in its own: inside a frame that is the lattice
        // level, so the carry was dropped on the next tick. Gulliver places the creature every tick anyway.
        if (Bodies.testSize(e) == null && Bodies.inCarry(e)) return 0;
        boolean player = e instanceof net.minecraft.world.entity.player.Player;
        if (e.level().isClientSide()) {
            // the client frames nothing but the local player, and only with the server's word (R5 frames, D250, D252)
            ClientHook h = client;
            if (h == null || !(h.predicts(e) || h.predictsVehicle(e))) return 0;
        } else if (Bodies.testSize(e) == null && fluidOnly.test(e)) {
            // keeps its own movement in the world; only its fluid update is framed (R5 fluid frames, D274)
            return 0;
        } else if (player && Bodies.testSize(e) == null && !playerPredicts.test(e)) {
            // A player resized by Gulliver is framed only when its client predicts the same frame: a server-only
            // frame made the client and the server disagree about every step (play-test 2026-12-08, D240, D252)
            return 0;
        }
        double l = Math.log(size) / Math.log(2.0D);
        if (Math.abs(l - current) <= 0.5D + HYSTERESIS) return current == 0 ? 0 : clamp(e, current, player);
        // the enabled lattices are the world's (the server's), not this side's own configuration (D253)
        return clamp(e, (int) Math.round(l), player);
    }

    private static int clamp(Entity e, int k, boolean player) {
        Level level = e.level();
        int min, max;
        if (level instanceof ServerLevel sl) {
            if (sl instanceof LatticeLevel) return 0;
            LatticeWorld w = LatticeWorld.of(sl);
            min = w.minLattice();
            max = w.maxLattice();
        } else {
            ClientHook h = client;
            if (h == null) return 0;
            min = h.minLattice(e);
            max = h.maxLattice(e);
        }
        if (player && Bodies.testSize(e) == null) min = playerMinLattice(level.dimensionType(), min);
        return Math.max(min, Math.min(max, k));
    }

    /**
     * The finest lattice a real player is framed in (R5 frames, D254): the
     * finest enabled one that fits a single level in this dimension. The
     * client holds no pages of a paged lattice (1/16 and finer in the
     * Overworld), so a smaller player moves in that frame with the rest of
     * its size left to Gulliver (the residual size). Pure, the same on
     * both sides.
     */
    public static int playerMinLattice(net.minecraft.world.level.dimension.DimensionType type, int min) {
        int k = Math.min(min, 0);
        while (k < 0 && gulliverblocks.lattice.LatticeGeometry.compute(type, k) == null) k++;
        return k;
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

    /** The body framed in this client level right now (client thread), or null. */
    public static @Nullable Entity framedInClient(Level l) {
        Entity e = currentClient;
        return e != null && e.level() == l ? e : null;
    }

    /** The body whose frame is active on this thread right now, or null. */
    public static @Nullable Entity framedBody() {
        return Thread.currentThread() == clientThread ? currentClient : current;
    }

    /** Whether the body is in its fluid frame now ({@link #enterFluid}; before 26.1 the fluid scan's loaded check asks, D416). */
    public static boolean inFluidFrame(Entity e) {
        State s = ((Body) e).gb$frame();
        return s != null && s.fluid && s.depth > 0;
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
        Level world = e.level();
        if (world instanceof FrameSpace || e.isRemoved()) return false;
        if (e instanceof LivingEntity le && le.isDeadOrDying()) return false;
        double inv = Math.scalb(1.0D, -k);
        Level level;
        if (world instanceof ServerLevel sl) {
            level = frameLevel(LatticeWorld.of(sl), k, e.getX() * inv, e.getY() * inv, e.getZ() * inv);
        } else {
            ClientHook h = client;
            level = h == null ? null : h.frameLevel(e, k, e.getX() * inv, e.getY() * inv, e.getZ() * inv);
        }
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

    private static boolean enterLevel(Entity e, Body b, @Nullable State s, Level world, Level level, int k) {
        double inv = Math.scalb(1.0D, -k);
        FrameSpace space = (FrameSpace) level;
        if (s == null) s = b.gb$frameOrCreate();
        s.k = k;
        s.depth = 1;
        s.level = level;
        s.space = space;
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
        s.fPos = carry && s.carryW.equals(s.wPos) ? s.carryF : aliasToFrame(s, space, s.wPos);
        s.fOld = carry && s.carryW.equals(s.wOld) ? s.carryF : aliasToFrame(s, space, s.wOld);
        s.fOldTick = carry && s.carryW.equals(s.wOldTick) ? s.carryF : aliasToFrame(s, space, s.wOldTick);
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
        //#if MC >= 1.21.11
        Vec3 known = a.gb$lastKnownPosition();
        if (known != null) a.gb$setLastKnownPosition(carry && s.carryW.equals(known) ? s.carryF : toFrame(space, known));
        a.gb$setLastKnownSpeed(a.gb$lastKnownSpeed().scale(inv));
        //#endif
        e.mainSupportingBlockPos = carry && s.carrySupportW.equals(s.wSupport) ? s.carrySupportF : Optional.empty();
        a.gb$setInBlockState(null);

        // 3. the level is the lattice's for the duration of the frame
        s.callback = a.gb$levelCallback();
        if (s.framed == null) s.framed = new FramedCallback(e);
        s.framed.delegate = s.callback;
        a.gb$setLevelCallback(s.framed);
        a.gb$setLevel(level);
        if (world.isClientSide()) {
            clientThread = Thread.currentThread();
            currentClient = e;
        } else {
            current = e;
        }
        return true;
    }

    /** Leaves the frame entered by the matching {@link #enter}. */
    public static void exit(Entity e) {
        State s = ((Body) e).gb$frame();
        if (s == null || s.depth == 0) return;
        if (--s.depth > 0) return;
        if (s.fluid) {
            s.depth = 1;
            exitFluid(e);
            return;
        }
        Level frameLevel = s.level;
        FrameSpace level = s.space;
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
        if (currentClient == e) currentClient = null;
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
        //#if MC >= 1.21.11
        Vec3 known = a.gb$lastKnownPosition();
        if (known != null) a.gb$setLastKnownPosition(known.equals(fPos) ? wPos : toWorld(level, known));
        a.gb$setLastKnownSpeed(a.gb$lastKnownSpeed().scale(f));
        //#endif
        Optional<BlockPos> support = e.mainSupportingBlockPos;
        Optional<BlockPos> supportW = support.equals(s.carrySupportF) && s.carryLevel == frameLevel ? s.carrySupportW
                : support.map(p -> BlockPos.containing(toWorld(level, Vec3.atCenterOf(p))));
        e.mainSupportingBlockPos = supportW;
        a.gb$setInBlockState(null);
        s.carryWorld = world;
        s.carryLevel = frameLevel;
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

    // ------------------------------------------------------------------ fluid frames (R5 fluid frames, D274-D279)

    /**
     * The lattice a body's fluid update runs in while the body itself moves
     * in the world by its own (Gulliver's) rules: the frame lattice of its
     * size, for small bodies only (D275), 0 for everyone else.
     */
    static int selectFluid(Entity e, @Nullable State s) {
        if (e.level().isClientSide()) {
            ClientHook h = client;
            if (h == null || !h.fluidOnly(e)) return 0;
        } else if (!fluidOnly.test(e)) {
            return 0;
        }
        if (Bodies.testSize(e) != null) return 0;
        double size = Bodies.size(e);
        int current = s == null ? 0 : s.fluidK;
        if (size >= 1.0D && current == 0) return 0;
        double l = Math.log(size) / Math.log(2.0D);
        int k = Math.abs(l - current) <= 0.5D + HYSTERESIS ? current : (int) Math.round(l);
        // a big body reads the world's fluids, which are exact for it: coarser fluid is presented to the world in exact slices (D275)
        if (k >= 0) return 0;
        return Math.min(0, clamp(e, k, true));
    }

    /**
     * Enters the body's fluid frame (R5 fluid frames, D274): for the fluid
     * update only ({@code Entity.updateFluidInteraction}: the scan for fluid
     * heights and eyes in fluid, the in-water flag, the splash, the current's
     * push) a small body that otherwise moves in the world is a body of its
     * frame size in the lattice level of its size, where the fine fluid is
     * exact and normal water is an ocean. Lighter than {@link #enter}:
     * nothing but the fields the update reads is converted, and
     * {@link #exitFluid} puts the world values back as they were (the body
     * doesn't move in there); only what the update changes comes back
     * converted: the push on the velocity, the reset fall distance, and the
     * measured heights (MixinEntityFluidFrame). True when framed now.
     */
    public static boolean enterFluid(Entity e) {
        Body b = (Body) e;
        State s = b.gb$frame();
        if (s != null && s.depth > 0) return false; // a framed body's fluids are its frame's already
        int k = selectFluid(e, s);
        Level world = e.level();
        Level level = null;
        if (k != 0 && !(world instanceof FrameSpace) && !e.isRemoved()) {
            double inv = Math.scalb(1.0D, -k);
            if (world instanceof ServerLevel sl) {
                level = frameLevel(LatticeWorld.of(sl), k, e.getX() * inv, e.getY() * inv, e.getZ() * inv);
            } else {
                ClientHook h = client;
                level = h == null ? null : h.frameLevel(e, k, e.getX() * inv, e.getY() * inv, e.getZ() * inv);
            }
        }
        if (level == null) {
            if (s != null) s.fluidK = 0;
            return false;
        }
        if (s == null) s = b.gb$frameOrCreate();
        double inv = Math.scalb(1.0D, -k);
        FrameSpace space = (FrameSpace) level;
        EntityFrameAccessor a = (EntityFrameAccessor) e;
        s.k = k;
        s.fluidK = k;
        s.fluid = true;
        s.depth = 1;
        s.level = level;
        s.space = space;
        s.world = world;
        s.wPos = e.position();
        s.wBlock = e.blockPosition();
        s.wChunk = e.chunkPosition();
        s.wBb = e.getBoundingBox();
        s.wDims = a.gb$dimensions();
        s.wEye = a.gb$eyeHeight();
        s.wDelta = a.gb$deltaMovement();
        s.fPos = toFrame(space, s.wPos);
        s.fDelta = s.wDelta.scale(inv);
        a.gb$setPosition(s.fPos);
        BlockPos fb = BlockPos.containing(s.fPos);
        a.gb$setBlockPosition(fb);
        a.gb$setChunkPosition(ChunkPos.containing(fb));
        a.gb$setDeltaMovement(s.fDelta);
        a.gb$setDimensions(scale(s.wDims, (float) inv));
        a.gb$setEyeHeight(s.wEye * (float) inv);
        // the body's own box, whatever gave it its shape, in frame coordinates
        Vec3 min = toFrame(space, new Vec3(s.wBb.minX, s.wBb.minY, s.wBb.minZ)), max = toFrame(space, new Vec3(s.wBb.maxX, s.wBb.maxY, s.wBb.maxZ));
        a.gb$setBb(new net.minecraft.world.phys.AABB(min, max));
        e.fallDistance *= inv;
        a.gb$setInBlockState(null);
        a.gb$setLevel(level);
        if (world.isClientSide()) {
            clientThread = Thread.currentThread();
            currentClient = e;
        } else {
            current = e;
        }
        return true;
    }

    /** Leaves the fluid frame entered by {@link #enterFluid}; returns its lattice (0 when the body wasn't in one). */
    public static int exitFluid(Entity e) {
        State s = ((Body) e).gb$frame();
        if (s == null || !s.fluid || s.depth == 0) return 0;
        if (--s.depth > 0) return 0;
        int k = s.k;
        double f = Math.scalb(1.0D, k);
        EntityFrameAccessor a = (EntityFrameAccessor) e;
        a.gb$setLevel(s.world);
        if (current == e) current = null;
        if (currentClient == e) currentClient = null;
        a.gb$setDimensions(s.wDims);
        a.gb$setEyeHeight(s.wEye);
        a.gb$setPosition(s.wPos);
        a.gb$setBlockPosition(s.wBlock);
        a.gb$setChunkPosition(s.wChunk);
        a.gb$setBb(s.wBb);
        Vec3 delta = a.gb$deltaMovement();
        a.gb$setDeltaMovement(delta.equals(s.fDelta) ? s.wDelta : delta.scale(f));
        e.fallDistance *= f;
        a.gb$setInBlockState(null);
        s.fluid = false;
        s.k = 0;
        if (!s.deferred.isEmpty()) {
            List<Runnable> run = new ArrayList<>(s.deferred);
            s.deferred.clear();
            for (Runnable r : run) r.run();
        }
        return k;
    }

    /** Runs {@code outside} with the body back in world units (AI, entity pushing); the frame resumes afterwards. */
    public static void outside(Entity e, Runnable outside) {
        State s = ((Body) e).gb$frame();
        if (s == null || s.depth == 0 || s.fluid) {
            // (nothing inside a fluid frame steps outside; if something ever does, it runs in the frame)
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
        if (e.level().isClientSide()) {
            // the client frames a body's whole tick only for a vehicle its player steers (R7 entities, D380)
            ClientHook h = client;
            if (h == null || !h.predictsVehicle(e)) return false;
        } else if (!(e.level() instanceof ServerLevel) || e.level() instanceof LatticeLevel) return false;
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
        if (s == null || s.space == null) return frame;
        return frame.equals(s.fPos) ? s.wPos : aliasToWorld(s, s.space, frame);
    }

    /** The frame point of a world point of a framed body: exact for the entry position and aliases. */
    public static Vec3 frameOf(Entity e, Vec3 world) {
        State s = activeFrame(e);
        if (s == null || s.space == null) return world;
        return world.equals(s.wPos) ? s.fPos : aliasToFrame(s, s.space, world);
    }

    private static Vec3 aliasToFrame(State s, FrameSpace level, Vec3 w) {
        for (int i = 0; i < s.aliases.size(); i += 2) if (s.aliases.get(i + 1).equals(w)) return s.aliases.get(i);
        return toFrame(level, w);
    }

    private static Vec3 aliasToWorld(State s, FrameSpace level, Vec3 f) {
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
        // A player in a coarse frame is charged its frame distance (R5 frames, D258): at the world distance an 8x
        // player died of its own jumps (1.25 frame blocks are 10 world blocks). Small players keep the world distance.
        double world = s.k > 0 && e instanceof net.minecraft.world.entity.player.Player && Bodies.testSize(e) == null
                ? fallDistance : fallDistance * Math.scalb(1.0D, s.k);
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
        if (s == null || !(s.level instanceof LatticeLevel ll)) return;
        s.portalLevel = ll;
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

    /**
     * A game event of the framed body in its lattice level: also emitted in the world at the mapped position, after
     * the frame (and from there in the other lattices, not back into this one, D328). False when it isn't the
     * framed body's.
     */
    public static boolean deferGameEvent(LatticeLevel l, Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {
        Entity e = framedIn(l);
        if (e == null || context.sourceEntity() != e) return false;
        State s = activeFrame(e);
        if (s == null || !(s.world instanceof ServerLevel world)) return false;
        Vec3 at = toWorld(l, pos);
        s.deferred.add(() -> gulliverblocks.lattice.LatticeEffects.fromLattice(l, () -> world.gameEvent(event, at, context)));
        return true;
    }

    // ------------------------------------------------------------------ coordinates

    /** World point to the level coordinates of a lattice level (absolute lattice = world x 2^-k, then the tile/page offsets). */
    public static Vec3 toFrame(FrameSpace l, Vec3 w) {
        int k = l.lattice();
        return new Vec3(Math.scalb(w.x, -k) - l.originX(), Math.scalb(w.y, -k) - l.originY(), Math.scalb(w.z, -k) - l.originZ());
    }

    public static Vec3 toWorld(FrameSpace l, Vec3 f) {
        int k = l.lattice();
        return new Vec3(Math.scalb(f.x + l.originX(), k), Math.scalb(f.y + l.originY(), k), Math.scalb(f.z + l.originZ(), k));
    }

    public static double toWorldX(FrameSpace l, double x) {
        return Math.scalb(x + l.originX(), l.lattice());
    }

    public static double toWorldY(FrameSpace l, double y) {
        return Math.scalb(y + l.originY(), l.lattice());
    }

    public static double toWorldZ(FrameSpace l, double z) {
        return Math.scalb(z + l.originZ(), l.lattice());
    }

    public static double toFrameX(FrameSpace l, double x) {
        return Math.scalb(x, -l.lattice()) - l.originX();
    }

    public static double toFrameY(FrameSpace l, double y) {
        return Math.scalb(y, -l.lattice()) - l.originY();
    }

    public static double toFrameZ(FrameSpace l, double z) {
        return Math.scalb(z, -l.lattice()) - l.originZ();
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

    //#if MC < 1.20.5
    //$$ /** The factor {@link #bodyDimensions} applies to a body now (before 1.20.5 an eye height is no part of the dimensions, D476). */
    //$$ public static float bodyFactor(Entity e) {
    //$$     State s = state(e);
    //$$     float f = (float) sizeFactor(e);
    //$$     return s != null && s.depth > 0 ? f * (float) Math.scalb(1.0D, -s.k) : f;
    //$$ }
    //$$
    //#endif
    /** Dimensions times a power of two (exact), also for fixed dimensions. */
    public static EntityDimensions scale(EntityDimensions d, float s) {
        if (s == 1.0F) return d;
        //#if MC >= 1.20.5
        return new EntityDimensions(d.width() * s, d.height() * s, d.eyeHeight() * s, d.attachments().scale(s, s, s), d.fixed());
        //#else
        //$$ return new EntityDimensions(d.width * s, d.height * s, d.fixed);
        //#endif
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
