package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.life.FramePaths;
import gulliverblocks.life.FramePaths.FramedPath;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static gulliverblocks.debug.SelfTest.check;

/**
 * P7 self-test (DESIGN.md 7.6): mobs living at scale. A 1/8 zombie paths
 * in its frame through a 1/8 doorway in a 1/8 room built with the octree,
 * and finds no way out once the doorway is closed. Area index 5.
 */
public final class SelfTestP7 implements SelfTestPart {
    private static final int O = SelfTestPart.origin(5), Y = 104;
    private static final Box AREA = new Box(O - 8, Y - 4, O - 8, O + 24, Y + 8, O + 24);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    /** The 1/8 room: walls at fine x, z = F + 2 and F + 9, three fine blocks high; the doorway in the x = F + 9 wall. */
    private static final int F = O << 3, FY = Y << 3, LO = F + 2, HI = F + 9, DOOR_Z = F + 5;
    /** Outside the room, in world units. */
    private static final Vec3 TARGET = new Vec3((F + 13.5D) / 8.0D, Y, (F + 5.5D) / 8.0D);

    @Override
    public String name() {
        return "P7";
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
        // Tick 0 is the main test's registration check: start at tick 1.
        if (t == 1) {
            prepare(world, w);
            room(w);
            SelfTest.noViolations(w, AREA, "P7 fixtures leave a valid tree");
        } else if (t == 3) {
            paths(world, w, true);
            for (int dy = 0; dy < 2; dy++) w.place(-3, HI, FY + dy, DOOR_Z, STONE, false);
        } else if (t == 5) {
            paths(world, w, false);
            for (int dy = 0; dy < 2; dy++) w.remove(-3, HI, FY + dy, DOOR_Z);
        } else if (t == 7) {
            followStart(world);
        } else if (t > 7 && t <= 300 && walker != null) {
            // the second pig starts when the first is through: two 1/8 pigs jam a 1/8 doorway, as two pigs jam a door
            if (follower != null) follower.tick(walker, 1.0D);
            if (follower == null || follower.done() || t == 300) {
                followCheck();
                navStart(world);
            }
        } else if (t == 460) {
            navCheck(w);
        } else if (t == 470) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
    }

    private static Mob walker, navigator;
    private static FramePaths.Follower follower;

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
    }

    // ------------------------------------------------------------------ fixtures

    private static void prepare(ServerLevel world, LatticeWorld w) {
        SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = AREA.minX(); x < AREA.maxX(); x++)
            for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                for (int y = AREA.minY(); y < AREA.maxY(); y++)
                    world.setBlock(p.set(x, y, z), y == Y - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
        w.levelOrCreate(-3, F, F);
    }

    /** A 1/8 room on the world's stone floor, three fine blocks high, with a 1 x 2 doorway. */
    private static void room(LatticeWorld w) {
        int placed = 0, wanted = 0;
        for (int x = LO; x <= HI; x++)
            for (int z = LO; z <= HI; z++) {
                if (x != LO && x != HI && z != LO && z != HI) continue;
                for (int dy = 0; dy < 3; dy++) {
                    if (x == HI && z == DOOR_Z && dy < 2) continue;
                    wanted++;
                    if (w.place(-3, x, FY + dy, z, STONE, false) == null) placed++;
                }
            }
        check(placed == wanted, "P7: the 1/8 room is built with the octree (" + placed + " of " + wanted + ")");
    }

    // ------------------------------------------------------------------ 7.6 path finding in the frame

    private static Mob zombie(ServerLevel world, Double size) {
        Mob z = EntityTypes.ZOMBIE.create(world, EntitySpawnReason.COMMAND);
        if (size != null) Bodies.setTestSize(z, size);
        z.refreshDimensions();
        z.snapTo((F + 5.5D) / 8.0D, Y, (F + 3.5D) / 8.0D, 0.0F, 0.0F);
        z.setOnGround(true);
        return z;
    }

    private static void paths(ServerLevel world, LatticeWorld w, boolean open) {
        Vec3 target = TARGET;
        Mob mob = zombie(world, 0.125D);
        FramedPath path = FramePaths.find(mob, target, 0, 16.0F);
        Vec3 back = mob.position();
        check(back.equals(new Vec3((F + 5.5D) / 8.0D, Y, (F + 3.5D) / 8.0D)) && mob.level() == world,
                "P7: path finding leaves the mob in the world at its world position (" + back + ")");
        if (open) {
            boolean door = false;
            int inWall = 0;
            Vec3 last = null;
            int n = path == null ? 0 : path.path().getNodeCount();
            for (int i = 0; i < n; i++) {
                Vec3 at = path.worldNode(i);
                if (Math.abs(at.x - (HI + 0.5D) / 8.0D) < 1e-9 && Math.abs(at.z - (DOOR_Z + 0.5D) / 8.0D) < 1e-9 && Math.abs(at.y - Y) < 1e-9) door = true;
                if (!w.classify(-3, (int) Math.floor(at.x * 8.0D), (int) Math.floor(at.y * 8.0D), (int) Math.floor(at.z * 8.0D)).state().isAir()) inWall++;
                last = at;
            }
            check(path != null && path.canReach() && door,
                    "P7: a 1/8 zombie finds a path through the 1/8 doorway (" + n + " nodes, through the door " + door + (n > 1 ? "" : ", " + FramePaths.probe(mob)) + ")");
            check(last != null && last.distanceTo(target) < 1e-9 && path.level().lattice() == -3,
                    "P7: ... the path is followed in world units: its end is the world target (" + last + ", want " + target + ")");
            check(n > 0 && inWall == 0, "P7: ... and goes around the 1/8 walls, never through them (" + inWall + " of " + n + " nodes in a wall)");
            check(FramePaths.find(zombie(world, null), target, 0, 16.0F) == null, "P7: a size-1 zombie has no frame path (it paths in the world)");
        } else {
            check(path == null || !path.canReach(),
                    "P7: with the doorway closed the 1/8 zombie finds no path out (" + (path == null ? "none" : path.path().getNodeCount() + " nodes, reach " + path.canReach()) + ")");
        }
    }

    /** A 1/8 pig (goals removed) follows its frame path in world units out of the room. */
    private static void followStart(ServerLevel world) {
        walker = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        Bodies.setTestSize(walker, 0.125D);
        walker.refreshDimensions();
        walker.snapTo((F + 5.5D) / 8.0D, Y, (F + 3.5D) / 8.0D, 0.0F, 0.0F);
        walker.setPermanentlyInvulnerable(true);
        walker.getGoalSelector().removeAllGoals(g -> true);
        world.addFreshEntity(walker);
        FramedPath path = FramePaths.find(walker, TARGET, 0, 16.0F);
        check(path != null && path.canReach(), "P7: the 1/8 pig finds its frame path out of the reopened room");
        if (path != null) follower = new FramePaths.Follower(path);
    }

    /** A second 1/8 pig is sent by vanilla navigation, which paths in its frame (MixinPathNavigationFrame). */
    private static void navStart(ServerLevel world) {
        navigator = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        Bodies.setTestSize(navigator, 0.125D);
        navigator.refreshDimensions();
        navigator.snapTo((F + 4.5D) / 8.0D, Y, (F + 6.5D) / 8.0D, 0.0F, 0.0F);
        navigator.setPermanentlyInvulnerable(true);
        navigator.getGoalSelector().removeAllGoals(g -> true);
        world.addFreshEntity(navigator);
        boolean sent = navigator.getNavigation().moveTo(TARGET.x, TARGET.y, TARGET.z, 1.0D);
        net.minecraft.world.level.pathfinder.Path np = navigator.getNavigation().getPath();
        check(sent && np != null && np.getNodeCount() > 1, "P7: vanilla navigation of a 1/8 pig gets a frame path (" + sent + ", " + (np == null ? "none" : np.getNodeCount() + " nodes") + ")");
    }

    private static void followCheck() {
        boolean out = walker != null && walker.getX() > (HI + 1) / 8.0D;
        double off = walker == null ? -1 : Math.hypot(walker.getX() - TARGET.x, walker.getZ() - TARGET.z);
        check(follower != null && follower.done() && out && off < 0.75D / 8.0D,
                "P7: the 1/8 pig walks its path in world units through the doorway to the target ("
                        + (walker == null ? "no pig" : walker.position()) + ", " + off + " from it, node " + (follower == null ? -1 : follower.next()) + ")");
        if (walker != null) walker.discard();
        walker = null;
        follower = null;
    }

    private static void navCheck(LatticeWorld w) {
        boolean navOut = navigator != null && navigator.getX() > (HI + 1) / 8.0D;
        check(navOut, "P7: the 1/8 pig sent by vanilla navigation leaves the room through the 1/8 doorway ("
                + (navigator == null ? "no pig" : navigator.position() + ", done " + navigator.getNavigation().isDone()) + ")");
        if (navigator != null) navigator.discard();
        navigator = null;
        SelfTest.noViolations(w, AREA, "P7 area valid after the walk");
    }
}
