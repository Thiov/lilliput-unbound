package gulliverblocks.life;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.AssignProfessionFromJobSite;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.GoToClosestVillage;
import net.minecraft.world.entity.ai.behavior.GoToPotentialJobSite;
import net.minecraft.world.entity.ai.behavior.InsideBrownianWalk;
import net.minecraft.world.entity.ai.behavior.InteractWithDoor;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.behavior.RingBell;
import net.minecraft.world.entity.ai.behavior.SetClosestHomeAsWalkTarget;
import net.minecraft.world.entity.ai.behavior.SetWalkTargetFromBlockMemory;
import net.minecraft.world.entity.ai.behavior.SleepInBed;
import net.minecraft.world.entity.ai.behavior.StrollAroundPoi;
import net.minecraft.world.entity.ai.behavior.StrollToPoi;
import net.minecraft.world.entity.ai.behavior.ValidateNearbyPoi;
import net.minecraft.world.entity.ai.behavior.VillageBoundRandomStroll;
import net.minecraft.world.entity.ai.behavior.WorkAtPoi;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The POI bridge (DESIGN.md 7.6, roadmap P7; D135-D138). A lattice level is
 * an ordinary server level, so the beds, workstations and bells placed in
 * lattice k are points of interest of that level's own POI manager. A mob's
 * brain runs in world units (AI, 7.6), where those points don't exist; so
 * the brain behaviours that are about blocks and points of interest
 * (finding and claiming one, checking it, walking to it, working at it,
 * sleeping in it, opening doors on the way) run in the mob's Scale Frame:
 * the mob stands in lattice k's level at its frame position, the behaviour
 * gets that level, and vanilla's code finds, claims and uses the lattice's
 * points with vanilla's own distances, now in frame blocks. Behaviours about
 * other entities stay in world units.
 *
 * What crosses between the two:
 * <ul>
 * <li>position memories ({@code HOME}, {@code JOB_SITE}, ...) hold the
 * lattice level's dimension and a frame position (exact, and saved with the
 * mob); vanilla's own "is this my dimension" checks keep world behaviours
 * away from them;</li>
 * <li>walk and look targets made in a frame are tagged with their lattice
 * level ({@code MixinBlockPosTrackerP7}): read in that frame they are the
 * frame position, read outside they are its world position;</li>
 * <li>{@code MoveToTargetSink} runs in the frame when the walk target is
 * such a tagged position, so "close enough" is counted in frame blocks.</li>
 * </ul>
 */
public final class FrameBehaviors {
    /** Declarative behaviours (lambdas handed to {@code BehaviorBuilder.create}) that run in the frame, by the class that declares them. */
    private static final Set<String> SOURCES = Set.of(
            AcquirePoi.class.getName(), ValidateNearbyPoi.class.getName(), AssignProfessionFromJobSite.class.getName(),
            SetWalkTargetFromBlockMemory.class.getName(), StrollAroundPoi.class.getName(), StrollToPoi.class.getName(),
            SetClosestHomeAsWalkTarget.class.getName(), VillageBoundRandomStroll.class.getName(), InsideBrownianWalk.class.getName(),
            GoToClosestVillage.class.getName(), InteractWithDoor.class.getName(), RingBell.class.getName(),
            net.minecraft.world.entity.ai.behavior.StrollToPoiList.class.getName(),
            // a frog lays its spawn on water of its lattice (round 12, D434)
            net.minecraft.world.entity.ai.behavior.TryLaySpawnOnFluidNearLand.class.getName());

    /** The lattice level a behaviour is running in right now (server thread), or null. */
    private static @Nullable LatticeLevel current;

    private FrameBehaviors() {
    }

    /** A walk or look target made in a frame knows its lattice level (MixinBlockPosTrackerP7). */
    public interface Tagged {
        @Nullable LatticeLevel gb$p7bLevel();
    }

    /** The lattice level of the behaviour running in a frame right now, or null. */
    public static @Nullable LatticeLevel current() {
        return current;
    }

    /** A position given in a lattice level's frame, as the reader sees it: the frame's own while in it, else the world's. */
    public static Vec3 position(LatticeLevel level, Vec3 frame) {
        LatticeLevel now = current;
        if (now == level) return frame;
        Vec3 world = ScaleFrame.toWorld(level, frame);
        return now == null ? world : ScaleFrame.toFrame(now, world);
    }

    // ------------------------------------------------------------------ declarative behaviours

    /** BehaviorBuilder.create RETURN: a behaviour declared by one of {@link #SOURCES} runs in the frame. */
    public static <E extends LivingEntity> OneShot<E> wrap(OneShot<E> inner, Object builder) {
        String name = builder.getClass().getName();
        int i = name.indexOf("$$Lambda");
        if (i < 0 || !SOURCES.contains(name.substring(0, i))) return inner;
        return new Framed<>(inner);
    }

    /** Whether a behaviour is one that runs in the frame (self-test). */
    public static boolean isFramed(Object behavior) {
        return behavior instanceof Framed<?>;
    }

    private static final class Framed<E extends LivingEntity> extends OneShot<E> {
        private final OneShot<E> inner;

        Framed(OneShot<E> inner) {
            this.inner = inner;
        }

        @Override
        public boolean trigger(ServerLevel level, E body, long timestamp) {
            if (!candidate(level, body)) return inner.trigger(level, body, timestamp);
            return inFrame(level, body, l -> inner.trigger(l, body, timestamp));
        }

        //#if MC >= 26.1
        @Override
        public Set<MemoryModuleType<?>> getRequiredMemories() {
            return inner.getRequiredMemories();
        }
        //#endif

        @Override
        public String debugString() {
            return inner.debugString();
        }

        @Override
        public String toString() {
            return inner.toString();
        }
    }

    // ------------------------------------------------------------------ class behaviours (MixinBehaviorP7)

    /** Whether a class behaviour's call for this body is to be re-run in the body's frame. */
    public static boolean wants(Behavior<?> behavior, ServerLevel level, LivingEntity body) {
        if (behavior instanceof WorkAtPoi || behavior instanceof GoToPotentialJobSite || behavior instanceof SleepInBed
                // a farmer's fields are blocks of its lattice (round 4, D192)
                || behavior instanceof net.minecraft.world.entity.ai.behavior.HarvestFarmland || behavior instanceof net.minecraft.world.entity.ai.behavior.UseBonemeal) return candidate(level, body);
        return behavior instanceof MoveToTargetSink && candidate(level, body) && framedTarget(body);
    }

    /** Whether brain code called for this body in world units could run in the body's frame instead. */
    public static boolean framedBody(ServerLevel level, LivingEntity body) {
        return candidate(level, body);
    }

    private static boolean candidate(ServerLevel level, LivingEntity body) {
        return !(level instanceof LatticeLevel) && body instanceof Mob mob && !(body.level() instanceof LatticeLevel) && FramePaths.framed(mob);
    }

    /** Whether the body's walk target is a position of a lattice (made by a behaviour in the frame). */
    private static boolean framedTarget(LivingEntity body) {
        if (!body.getBrain().checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_PRESENT)) return false;
        Optional<WalkTarget> target = body.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
        if (target.isEmpty()) return false;
        PositionTracker tracker = target.get().getTarget();
        return tracker instanceof Tagged t && t.gb$p7bLevel() != null;
    }

    /**
     * Runs a piece of brain code in the body's frame, handing it the lattice
     * level (the world level when the body can't be framed after all).
     */
    public static <T> T inFrame(ServerLevel level, LivingEntity body, Function<ServerLevel, T> call) {
        boolean entered = ScaleFrame.enter(body);
        LatticeLevel before = current;
        try {
            if (entered && body.level() instanceof LatticeLevel l) {
                current = l;
                return call.apply(l);
            }
            return call.apply(level);
        } finally {
            current = before;
            if (entered) ScaleFrame.exit(body);
        }
    }

    /** Enters the body's frame for a behaviour call; the lattice level, or null when the body can't be framed. */
    public static @Nullable LatticeLevel enter(LivingEntity body) {
        if (!ScaleFrame.enter(body)) return null;
        if (body.level() instanceof LatticeLevel l) return l;
        ScaleFrame.exit(body);
        return null;
    }

    /** Sets the running behaviour's lattice level; returns the one before (to put back). */
    public static @Nullable LatticeLevel swap(@Nullable LatticeLevel level) {
        LatticeLevel before = current;
        current = level;
        return before;
    }

    // ------------------------------------------------------------------ sleeping (MixinLivingEntityP7)

    /**
     * A framed mob's bed is a block of its lattice: its sleeping position is a
     * frame position (D137). The frame block of a world position handed in
     * from outside a frame.
     */
    public static BlockPos frameBlock(LatticeLevel l, BlockPos world) {
        return BlockPos.containing(ScaleFrame.toFrame(l, Vec3.atCenterOf(world)));
    }
}
