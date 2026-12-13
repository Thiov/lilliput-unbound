package gulliverblocks.life;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;

/**
 * Goals about blocks at the mob's size (round 13, D517; D435's pattern for every such goal in one place). Vanilla's AI
 * runs in world units, so a 1/8 rabbit nibbled the normal carrot crop over it and a 1/8 zombie broke a normal door. A goal
 * that searches for, walks to and changes blocks ({@code MoveToBlockGoal} with all its subclasses, the door goals, an
 * enderman's two, a silverfish's two: the mixins that implement {@link Framed}) runs in a framed mob's Scale Frame, from
 * its check to its end: {@code MixinWrappedGoalR13L} sends every call of the goal selector through here. Inside, the
 * mob stands at its frame position in its lattice's level; vanilla's search distances, reach and positions count in frame
 * blocks, its path is searched in the frame (D136), and what it changes are blocks of that level. A block of another
 * scale is a marker there: not a carrot crop, not a door, so it is left alone.
 *
 * <p>Two cases look in the world after the frame had nothing: a bigger mob (as a bigger grazer, D435: its frame shows
 * normal blocks as split cells, and vanilla lets it use them), except where it would make matter (an enderman, a turtle's
 * eggs); and a goal that only goes to a block ({@link OnlyGoes}: cats to beds, striders to lava, turtles to water).
 */
public final class BlockGoals {
    private BlockGoals() {}

    /** A goal about blocks; keeps the lattice level it runs in (null: the world, as vanilla). */
    public interface Framed {
        Mob gb$r13lMob();

        @Nullable LatticeLevel gb$r13lLevel();

        void gb$r13lLevel(@Nullable LatticeLevel level);

        /** The frame's check failed: whether the check may be repeated in the world (its own cooldown reset). */
        boolean gb$r13lAgain();
    }

    /** A goal that changes no block: small mobs, too, go to the world's when their frame has none. */
    public interface OnlyGoes {}

    /** A goal whose mob must not use blocks of another scale at all (it would turn one scale's matter into another's). */
    public interface OwnScaleOnly {}

    /** A goal left in world units (a drowned looking for the beach: it compares its height with the sea level). */
    public interface Unframed {}

    /** The lattice level a goal runs in right now (server thread), or null. */
    private static @Nullable LatticeLevel active;

    /** The level a framed goal of this mob runs in right now, or null. */
    public static @Nullable LatticeLevel active(Mob mob) {
        LatticeLevel l = active;
        return l != null && mob.level() == l ? l : null;
    }

    /** Runs {@code body} in the mob's frame ({@code want}: only in that lattice level); {@code otherwise} when that can't be. */
    private static <T> T in(Mob mob, @Nullable LatticeLevel want, Function<LatticeLevel, T> body, T otherwise) {
        LatticeLevel l = FrameBehaviors.enter(mob);
        if (l == null) return otherwise;
        LatticeLevel before = FrameBehaviors.swap(l), activeBefore = active;
        active = l;
        try {
            return want == null || want == l ? body.apply(l) : otherwise;
        } finally {
            active = activeBefore;
            FrameBehaviors.swap(before);
            ScaleFrame.exit(mob);
        }
    }

    private static boolean framed(Mob mob) {
        return mob.level() instanceof ServerLevel world && FrameBehaviors.framedBody(world, mob);
    }

    public static boolean canUse(Goal goal) {
        if (!(goal instanceof Framed f) || goal instanceof Unframed) return goal.canUse();
        f.gb$r13lLevel(null);
        Mob mob = f.gb$r13lMob();
        if (!framed(mob)) return goal.canUse();
        LatticeLevel found = in(mob, null, l -> goal.canUse() ? l : null, null);
        if (found != null) {
            f.gb$r13lLevel(found);
            return true;
        }
        boolean world = goal instanceof OnlyGoes || Bodies.size(mob) > 1.0D && !(goal instanceof OwnScaleOnly);
        return world && f.gb$r13lAgain() && goal.canUse();
    }

    private static @Nullable LatticeLevel levelOf(Goal goal) {
        return goal instanceof Framed f ? f.gb$r13lLevel() : null;
    }

    public static boolean canContinueToUse(Goal goal) {
        LatticeLevel at = levelOf(goal);
        // a mob whose size changed meanwhile has another frame: its block position means nothing there
        return at == null ? goal.canContinueToUse() : in(((Framed) goal).gb$r13lMob(), at, l -> goal.canContinueToUse(), false);
    }

    /** start or tick of a goal, in its frame. */
    public static void run(Goal goal, Runnable call) {
        LatticeLevel at = levelOf(goal);
        if (at == null) {
            call.run();
            return;
        }
        Mob mob = ((Framed) goal).gb$r13lMob();
        in(mob, at, l -> {
            boolean empty = mob.getMainHandItem().isEmpty();
            call.run();
            // a berry a fox took into its mouth is matter of the bush's lattice (the dropped ones get it at the export)
            if (empty) {
                ItemStack got = mob.getMainHandItem();
                if (!got.isEmpty() && ItemScale.of(got) == 0) mob.setItemSlot(EquipmentSlot.MAINHAND, ItemScale.with(got, l.lattice()));
            }
            return null;
        }, null);
    }

    /** stop of a goal: in its frame when that is still there, else as it is (it must always be told). */
    public static void stop(Goal goal) {
        LatticeLevel at = levelOf(goal);
        if (at == null) {
            goal.stop();
            return;
        }
        boolean told = in(((Framed) goal).gb$r13lMob(), at, l -> {
            goal.stop();
            return true;
        }, false);
        if (!told) goal.stop();
        ((Framed) goal).gb$r13lLevel(null);
    }

    // ------------------------------------------------------------------ a snow golem's trail

    /**
     * Vanilla's four cells around a snow golem's feet, in its frame: snow layers of its lattice. False when the golem
     * isn't framed (vanilla's loop then).
     */
    public static boolean snowTrail(Mob golem) {
        if (!framed(golem)) return false;
        return in(golem, null, l -> {
            BlockState snow = Blocks.SNOW.defaultBlockState();
            Vec3 at = golem.position();
            for (int i = 0; i < 4; i++) {
                BlockPos p = BlockPos.containing(at.x + (i % 2 * 2 - 1) * 0.25D, at.y, at.z + (i / 2 % 2 * 2 - 1) * 0.25D);
                if (!l.getBlockState(p).isAir() || !snow.canSurvive(l, p)) continue;
                if (l.setBlock(p, snow, Block.UPDATE_ALL)) l.gameEvent(GameEvent.BLOCK_PLACE, p, GameEvent.Context.of(golem, snow));
            }
            return true;
        }, true);
    }
}
