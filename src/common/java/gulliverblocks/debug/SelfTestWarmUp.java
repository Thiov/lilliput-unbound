package gulliverblocks.debug;

import gulliverblocks.GulliverBlocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickContainerAccess;

/**
 * The place phase's clock starts only when the world is quiet (round 13, D519; D460 for every station at once). A fresh
 * self-test world queues hundreds of thousands of worldgen block ticks (leaves, sand, gravel) in the chunks its parts
 * force, vanilla runs at most 65,536 a game tick, oldest first, and none before the chunks tick; and entities added to a
 * chunk are found only after its promotion reached the entity sections. A station that looked after a fixed number of
 * ticks met either. So the parts' areas are forced here first, and place tick 0 comes when all of them tick their
 * entities and none has an overdue block or fluid tick left. Not ready after {@link #DEADLINE} ticks is a failure (and
 * the parts run all the same, with what they then find).
 */
final class SelfTestWarmUp {
    private static final int DEADLINE = 1200;
    /** Chunk columns around a part's origin: 16 before it to 79 after it, both ways (every early part's area). */
    private static final int BEFORE = 16, AFTER = 79;
    /** Parts not warmed: 6 and 9 run only with other lattice ranges (and then force their own), 8 tests chunks loading. */
    private static final java.util.Set<Integer> NOT = java.util.Set.of(6, 8, 9);
    private static final int LAST = 37;

    private static int since = -1, ticking = -1;

    private SelfTestWarmUp() {}

    private interface Area {
        boolean at(int x0, int z0, int x1, int z1);
    }

    /** Every area in turn while {@code each} is true; whether it was for all. */
    private static boolean all(Area each) {
        if (!each.at(4096 - 16, 4096 - 16, 4096 + 143, 4096 + 143)) return false;
        for (int i = 1; i <= LAST; i++) {
            int o = SelfTestPart.origin(i);
            if (!NOT.contains(i) && !each.at(o - BEFORE, o - BEFORE, o + AFTER, o + AFTER)) return false;
        }
        return true;
    }

    /** Called every tick until it answers true: the place phase may start. */
    static boolean done(MinecraftServer server) {
        ServerLevel world = server.overworld();
        int now = server.getTickCount();
        if (since < 0) {
            since = now;
            all((x0, z0, x1, z1) -> {
                SelfTest.forceArea(world, x0, z0, x1, z1, true);
                return true;
            });
            return false;
        }
        if (ticking < 0 && all((x0, z0, x1, z1) -> SelfTest.entitiesTick(world, x0, z0, x1, z1))) ticking = now - since;
        boolean ready = ticking >= 0 && all((x0, z0, x1, z1) -> quiet(world, x0, z0, x1, z1));
        if (!ready && now - since < DEADLINE) return false;
        if (!ready) SelfTest.check(false, "the self-test's chunks tick and their worldgen ticks are done " + DEADLINE + " ticks after they were forced");
        GulliverBlocks.LOGGER.info("selftest warm-up: every area ticks its entities after {} ticks, {} after {}", ticking, ready ? "quiet" : "NOT quiet", now - since);
        return true;
    }

    /** No block or fluid tick of these chunks is overdue. */
    private static boolean quiet(ServerLevel world, int x0, int z0, int x1, int z1) {
        long time = world.getGameTime();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                LevelChunk chunk = world.getChunk(cx, cz);
                if (overdue(chunk.getBlockTicks(), time) || overdue(chunk.getFluidTicks(), time)) return false;
            }
        return true;
    }

    private static boolean overdue(TickContainerAccess<?> ticks, long time) {
        if (!(ticks instanceof LevelChunkTicks<?> t)) return false;
        ScheduledTick<?> next = t.peek();
        return next != null && next.triggerTick() < time;
    }

    /** The world must not be saved with the chunks still forced. */
    static void release(MinecraftServer server) {
        if (since < 0) return;
        all((x0, z0, x1, z1) -> {
            SelfTest.forceArea(server.overworld(), x0, z0, x1, z1, false);
            return true;
        });
    }
}
