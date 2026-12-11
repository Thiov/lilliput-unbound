package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.life.FrameBehaviors;
import gulliverblocks.life.FramePaths;
import gulliverblocks.life.FramePaths.FramedPath;
import gulliverblocks.life.LatticeSpawner;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.behavior.SetEntityLookTarget;
import net.minecraft.world.entity.ai.behavior.WorkAtPoi;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static gulliverblocks.debug.SelfTest.check;

/**
 * P7 self-test (DESIGN.md 7.6): mobs living at scale. A 1/8 zombie paths
 * in its frame through a 1/8 doorway in a 1/8 room built with the octree,
 * and finds no way out once the doorway is closed; 1/8 pigs walk such
 * paths without hopping and jump a 1/8 step; natural spawning per lattice
 * (proximity from the world, distances in lattice blocks, the lattice's own
 * floor, light, caps); a 1/8 villager claims a 1/8 bed, bell and
 * workstation, sleeps, wakes, takes the job and works; its village calls a
 * 1/8 golem. Area index 5.
 */
public final class SelfTestP7 implements SelfTestPart {
    private static final int O = SelfTestPart.origin(5), Y = 104;
    private static final Box AREA = new Box(O - 8, Y - 4, O - 8, O + 24, Y + 8, O + 24);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    /** The 1/8 room: walls at fine x, z = F + 2 and F + 9, three fine blocks high; the doorway in the x = F + 9 wall. */
    private static final int F = O << 3, FY = Y << 3, LO = F + 2, HI = F + 9, DOOR_Z = F + 5;
    /** Outside the room, in world units. */
    private static final Vec3 TARGET = new Vec3((F + 13.5D) / 8.0D, Y, (F + 5.5D) / 8.0D);
    /** A 3 x 3 platform one fine block high, south of the room (jump decisions). */
    private static final int STEP_X = F + 4, STEP_Z = F + 14;
    /** The dark 1/8 cave (spawning): inside 12 x 12, the west half on a 1/8 stone floor, the east half on the world's floor. */
    private static final int CX = (O + 8) << 3, CZ = (O + 8) << 3, CAVE = 12, OWN = 6;
    /** A sunlit 8 x 8 patch of 1/8 grass. */
    private static final int MX = (O + 8) << 3, MZ = (O + 14) << 3;
    /** The 1/8 village: a 16 x 16 floor of 1/8 stone with a bed, a fletching table and a bell on it. */
    private static final int VX = (O + 16) << 3, VZ = (O + 8) << 3, VY = FY + 1;
    private static final int[] BED_HEAD = {VX + 3, VY, VZ + 2}, BED_FOOT = {VX + 2, VY, VZ + 2}, TABLE = {VX + 2, VY, VZ + 9}, BELL = {VX + 10, VY, VZ + 5};
    private static final String VILLAGER_TAG = "gulliver_blocks.selftest.p7";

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
            fixtures(w);
            SelfTest.noViolations(w, AREA, "P7 fixtures leave a valid tree");
        } else if (t == 2) {
            // night: villagers rest (the whole server's clock; back to day once the villager sleeps)
            SelfTest.command(server, "time set 12500");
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
            walkerTop = Math.max(walkerTop, walker.getY());
            if (follower == null || follower.done() || t == 300) {
                followCheck();
                navStart(world);
            }
        } else if (t == 460) {
            navCheck(w);
        } else if (t == 470) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
        // the rest of P7 (its own ticks, beside the walks above)
        if (t == 10) {
            villageStart(world);
            climbStart(world);
        }
        if (t > 10 && t <= 200 && climber != null) {
            if (climb != null) climb.tick(climber, 1.0D);
            climberTop = Math.max(climberTop, climber.getY());
            if (climb == null || climb.done() || t == 200) climbCheck();
        }
        if (t > 10 && morning < 0 && villager != null) {
            if (ticking < 0 && world.isPositionEntityTicking(villager.blockPosition())) ticking = t;
            if (firstTick < 0 && villager.tickCount > 0) firstTick = t;
            if (homeAt < 0 && memory(villager, MemoryModuleType.HOME).isPresent()) {
                homeAt = t;
                // The stroll it began while it had no bed ends here (D190). Vanilla only walks a villager to its bed
                // once it has no other walk target, and a homeless villager at night strolls up to 15 blocks
                // (GoToClosestVillage): on this 16 x 16 floor that often leads off the lattice's blocks and took
                // 60 to 190 ticks to give up.
                villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
                villager.getNavigation().stop();
            }
            if (asleepAt < 0 && villager.isSleeping()) asleepAt = t;
            // what it does between the claim and the sleep, should a night be slow again (see docs/status/R4-life.md)
            if (homeAt >= 0 && asleepAt < 0 && t % 20 == 0) {
                Brain<Villager> brain = villager.getBrain();
                gulliverblocks.GulliverBlocks.LOGGER.info("selftest note P7 night, tick {}: awake at fine ({}, {}, {}) from the village corner, bed head at (3.5, 0, 2.5); on ground {}, activity {}, walk target {}, navigating {}, can't reach since {}",
                        t, villager.getX() * 8.0D - VX, villager.getY() * 8.0D - VY, villager.getZ() * 8.0D - VZ, villager.onGround(),
                        brain.getActiveNonCoreActivity().map(Object::toString).orElse("none"), brain.hasMemoryValue(MemoryModuleType.WALK_TARGET),
                        !villager.getNavigation().isDone(), memory(villager, MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE).map(Object::toString).orElse("never"));
            }
            // The night ends when the villager has slept for a few ticks, at the latest at NIGHT_END (D190): the day
            // starts as early as it can, and a slow night has room.
            if (asleepAt >= 0 && t >= asleepAt + 5 && memory(villager, MemoryModuleType.MEETING_POINT).isPresent() || t == NIGHT_END) {
                asleep(world, w);
                SelfTest.command(server, "time set 2000");
                morning = t + 30;
            }
        }
        if (t == morning) {
            awake(w);
            spawning(server, world, w);
            caps(server, world, w);
            golem(world);
        } else if (t == 440) {
            work(world, w);
        } else if (t == 465) {
            if (villager != null) villager.setNoAi(true);
        }
    }

    private static Mob walker, navigator, climber;
    private static FramePaths.Follower follower, climb;
    private static double walkerTop, climberTop;
    private static Villager villager;
    /** Place ticks of the villager's night: its chunk entity-ticking, its first own tick, the bed claimed, asleep (-1: never). */
    private static int ticking = -1, firstTick = -1, homeAt = -1, asleepAt = -1;
    /** The latest place tick the night lasts to; the tick of the morning checks (30 after the night's end, -1 during the night). */
    private static final int NIGHT_END = 330;
    private static int morning = -1;

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
        if (t == 0) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        } else if (t == 60) {
            restored(world, w);
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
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

    private static int[] count = new int[2];

    private static void put(LatticeWorld w, int x, int y, int z, BlockState state) {
        count[1]++;
        if (w.place(-3, x, y, z, state, false) == null) count[0]++;
    }

    /** The step, the cave, the grass and the village, all 1/8, on the world's stone floor. */
    private static void fixtures(LatticeWorld w) {
        count = new int[2];
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) put(w, STEP_X + x, FY, STEP_Z + z, STONE);
        // the cave: walls and a roof around 12 x 12; a 1/8 floor under the west half only
        for (int x = -1; x <= CAVE; x++)
            for (int z = -1; z <= CAVE; z++) {
                boolean wall = x < 0 || z < 0 || x == CAVE || z == CAVE;
                if (wall) for (int dy = 0; dy < 4; dy++) put(w, CX + x, FY + dy, CZ + z, STONE);
                else if (x < OWN) put(w, CX + x, FY, CZ + z, STONE);
                put(w, CX + x, FY + 4, CZ + z, STONE);
            }
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) put(w, MX + x, FY, MZ + z, Blocks.GRASS_BLOCK.defaultBlockState());
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) put(w, VX + x, FY, VZ + z, STONE);
        BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        put(w, BED_FOOT[0], BED_FOOT[1], BED_FOOT[2], bed.setValue(AbstractBedBlock.PART, BedPart.FOOT));
        put(w, BED_HEAD[0], BED_HEAD[1], BED_HEAD[2], bed.setValue(AbstractBedBlock.PART, BedPart.HEAD));
        put(w, TABLE[0], TABLE[1], TABLE[2], Blocks.FLETCHING_TABLE.defaultBlockState());
        put(w, BELL[0], BELL[1], BELL[2], Blocks.BELL.defaultBlockState());
        check(count[0] == count[1], "P7: the 1/8 step, cave, grass and village are built with the octree (" + count[0] + " of " + count[1] + ")");
    }

    private static Vec3 worldAt(double fx, double fy, double fz) {
        return new Vec3(fx / 8.0D, fy / 8.0D, fz / 8.0D);
    }

    private static <T extends Mob> T eighth(T mob, Vec3 at) {
        Bodies.setTestSize(mob, 0.125D);
        mob.refreshDimensions();
        mob.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        mob.setPermanentlyInvulnerable(true);
        return mob;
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
        walkerTop = walker.getY();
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
        // jump decisions in frame units: the room stands in a world split cell, which is not a block in the pig's way
        check(walkerTop - Y < 0.01D / 8.0D, "P7: ... without hopping: walking the flat floor through split cells it never leaves the ground (highest "
                + (walkerTop - Y) * 8.0D + " fine blocks above it)");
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

    // ------------------------------------------------------------------ jump decisions in frame units

    /** A 1/8 pig is sent onto the platform, one fine block up: more than its step, so it has to jump. */
    private static void climbStart(ServerLevel world) {
        climber = eighth(EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND), worldAt(STEP_X + 1.5D, FY, STEP_Z - 3.5D));
        climber.getGoalSelector().removeAllGoals(g -> true);
        world.addFreshEntity(climber);
        climberTop = climber.getY();
        FramedPath path = FramePaths.find(climber, worldAt(STEP_X + 1.5D, FY + 1, STEP_Z + 1.5D), 0, 16.0F);
        check(path != null && path.canReach(), "P7: a 1/8 pig finds a frame path onto a platform one 1/8 block up ("
                + (path == null ? "none" : path.path().getNodeCount() + " nodes, reach " + path.canReach()) + ")");
        if (path != null) climb = new FramePaths.Follower(path);
    }

    private static void climbCheck() {
        double up = (climber.getY() - Y) * 8.0D;
        boolean on = climber.getX() * 8.0D > STEP_X && climber.getX() * 8.0D < STEP_X + 3 && climber.getZ() * 8.0D > STEP_Z && climber.getZ() * 8.0D < STEP_Z + 3;
        check(climb != null && climb.done() && on && Math.abs(up - 1.0D) < 0.01D,
                "P7: ... and jumps up onto it: a step of one frame block is decided in frame units (" + up + " fine blocks up, on the platform " + on
                        + ", highest " + (climberTop - Y) * 8.0D + ")");
        climber.discard();
        climber = null;
        climb = null;
    }

    // ------------------------------------------------------------------ natural spawning per lattice

    private static int forced(LatticeLevel l, MobCategory category, BlockPos start, int attempts, int enough) {
        int n = 0;
        LevelChunk chunk = l.getChunkAt(start);
        for (int i = 0; i < attempts && n < enough; i++) n += LatticeSpawner.spawnAt(l, chunk, category, start, 1000);
        return n;
    }

    private static List<Entity> latticeMobs(ServerLevel world) {
        List<Entity> out = new ArrayList<>();
        for (Entity e : world.getAllEntities()) {
            if (Exporter.home(e) == -3 && e.getX() >= AREA.minX() && e.getX() < AREA.maxX() && e.getZ() >= AREA.minZ() && e.getZ() < AREA.maxZ()) out.add(e);
        }
        return out;
    }

    private static void spawning(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.tileAt(-3, CX, CZ);
        BlockPos own = l.levelPos(CX + 3, FY + 1, CZ + 6), worldFloor = l.levelPos(CX + 9, FY, CZ + 6), grass = l.levelPos(MX + 4, FY + 1, MZ + 4);
        Vec3 cave = worldAt(CX + 3.5D, FY + 1, CZ + 6.5D);
        int light = l.getMaxLocalRawBrightness(own), day = l.getMaxLocalRawBrightness(grass);
        // 0: the lattice's light engine sees the world's floor under the half without a 1/8 floor (round 3, D150)
        check(light == 0 && day > 7, "P7: the roofed 1/8 cave is dark and the 1/8 grass sunlit, in the lattice's composed light (" + light + ", " + day
                + "; sky " + l.getBrightness(net.minecraft.world.level.LightLayer.SKY, own) + ", block " + l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, own) + ")");

        // proximity is answered by the world, in lattice blocks
        int none = forced(l, MobCategory.MONSTER, own, 60, 1);
        ServerPlayer player = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gulliver_blocks_p7".getBytes()), "gb_p7"),
                ClientInformation.createDefault());
        LatticeSpawner.TEST_PLAYERS.add(player);
        try {
            player.setPos(cave.x + 1.0D, Y, cave.z);
            int near = forced(l, MobCategory.MONSTER, own, 60, 1);
            player.setPos(cave.x, Y, cave.z + 20.0D);
            int far = forced(l, MobCategory.MONSTER, own, 60, 1);
            check(none == 0 && near == 0 && far == 0, "P7: no 1/8 monsters without a player of the world in range: none at all " + none
                    + ", one 8 lattice blocks away (1 world block) " + near + ", one 160 lattice blocks away (20 world blocks) " + far);

            player.setPos(cave.x, Y, cave.z + 8.0D);
            int spawned = forced(l, MobCategory.MONSTER, own, 400, 1);
            List<Entity> mobs = latticeMobs(world);
            boolean sized = !mobs.isEmpty(), inside = true, monsters = true;
            // A jockey comes as two bodies (spider and skeleton, chicken and baby zombie) for one count of vanilla's
            // callback: up to one more body per spawned mob, and a jockey's chicken is no monster (round 4, D190).
            StringBuilder types = new StringBuilder();
            for (Entity e : mobs) {
                sized &= Bodies.size(e) == 0.125D && e.level() == world;
                monsters &= e.getType().getCategory() == MobCategory.MONSTER || e.getType() == EntityTypes.CHICKEN;
                double fx = e.getX() * 8.0D, fy = e.getY() * 8.0D, fz = e.getZ() * 8.0D;
                inside &= fx > CX && fx < CX + OWN && fz > CZ && fz < CZ + CAVE && Math.abs(fy - (FY + 1)) < 1.0D;
                types.append(types.length() == 0 ? "" : ", ").append(e.getType().toShortString());
            }
            check(spawned > 0 && mobs.size() >= spawned && mobs.size() <= 2 * spawned && sized && monsters && inside,
                    "P7: with a player 64 lattice blocks away (8 world blocks) vanilla's spawner grows 1/8 monsters in the dark 1/8 cave: " + spawned
                            + " spawned, " + mobs.size() + " in the world with home -3 (" + types
                            + "), size 1/8 " + sized + ", monsters " + monsters + ", on the cave's 1/8 floor " + inside + ", biome "
                            + world.getBiome(BlockPos.containing(cave)).getRegisteredName());
            for (Entity e : mobs) e.discard();

            int onWorldFloor = forced(l, MobCategory.MONSTER, worldFloor, 100, 1);
            check(onWorldFloor == 0 && latticeMobs(world).isEmpty(), "P7: none on the world's floor in the same cave: a lattice grows mobs on its own blocks ("
                    + onWorldFloor + ")");
            Vec3 meadow = worldAt(MX + 4.5D, FY + 1, MZ + 4.5D);
            player.setPos(meadow.x + 8.0D, Y, meadow.z);
            int inTheSun = forced(l, MobCategory.MONSTER, grass, 100, 1);
            check(inTheSun == 0 && latticeMobs(world).isEmpty(), "P7: no 1/8 monsters on the sunlit 1/8 grass (" + inTheSun + ")");
            int animals = forced(l, MobCategory.CREATURE, grass, 400, 1);
            List<Entity> herd = latticeMobs(world);
            boolean grazing = animals > 0 && herd.size() == animals;
            for (Entity e : herd) {
                grazing &= Bodies.size(e) == 0.125D && e.getType().getCategory() == MobCategory.CREATURE
                        && e.getX() * 8.0D > MX && e.getX() * 8.0D < MX + 8 && e.getZ() * 8.0D > MZ && e.getZ() * 8.0D < MZ + 8;
            }
            check(grazing, "P7: the 1/8 grass grows the animals of the world's biome there, 1/8 and on the grass (" + animals + " spawned"
                    + (herd.isEmpty() ? "" : ", " + herd.get(0).getType().toShortString()) + ")");
            for (Entity e : herd) e.discard();
        } finally {
            LatticeSpawner.TEST_PLAYERS.remove(player);
        }
    }

    private static void caps(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        ServerPlayer player = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gulliver_blocks_p7".getBytes()), "gb_p7"),
                ClientInformation.createDefault());
        Vec3 cave = worldAt(CX + 3.5D, FY + 1, CZ + 6.5D);
        player.setPos(cave.x, Y, cave.z + 8.0D);
        check(LatticeSpawner.tickWorld(world) == 0, "P7: a spawning pass without players does nothing");
        LatticeSpawner.TEST_PLAYERS.add(player);
        try {
            int spots = LatticeSpawner.spots(world, -3).size();
            int cap = LatticeSpawner.cap(MobCategory.MONSTER, spots);
            int m = MobCategory.MONSTER.ordinal(), passes = 0;
            while (passes < 6000 && LatticeSpawner.counts(world, -3)[m] < cap) {
                LatticeSpawner.tickWorld(world);
                passes++;
            }
            int reached = LatticeSpawner.counts(world, -3)[m];
            // other parts' test mobs of lattice -3 (spawner pigs, loot cows, arrow targets) count too: natural passes
            // must add nothing to a category at or above its cap, whatever those parts left there
            int[] before = LatticeSpawner.counts(world, -3).clone();
            for (int i = 0; i < 300; i++) LatticeSpawner.tickWorld(world);
            int[] after = LatticeSpawner.counts(world, -3);
            boolean within = true;
            for (MobCategory c : MobCategory.values()) if (c != MobCategory.MISC)
                within &= after[c.ordinal()] <= Math.max(before[c.ordinal()], LatticeSpawner.cap(c, spots));
            check(spots > 0 && cap == (70 * spots + 288) / 289 && reached == cap && after[m] == cap && within,
                    "P7: natural passes fill lattice -3 up to its own cap and stop: " + spots + " spawnable 1/8 chunks, cap " + cap + " monsters, "
                            + reached + " after " + passes + " passes, " + after[m] + " after 300 more, every category within its cap " + within);

            // the world's own cap doesn't count them
            //#if MC >= 26.3
            NaturalSpawner.SpawnState state = NaturalSpawner.createState(289, world, (pos, out) -> {
            //#else
            //$$ NaturalSpawner.SpawnState state = NaturalSpawner.createState(289, world.getAllEntities(), (pos, out) -> {
            //#endif
                LevelChunk c = world.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(pos), net.minecraft.world.level.ChunkPos.getZ(pos));
                if (c != null) out.accept(c);
            }, new LocalMobCapCalculator(world.getChunkSource().chunkMap));
            int worlds = 0;
            for (Entity e : world.getAllEntities()) {
                if (e instanceof Mob mob && !mob.isPersistenceRequired() && !mob.requiresCustomPersistence() && Exporter.home(e) == 0
                        && e.getType().getCategory() == MobCategory.MONSTER) worlds++;
            }
            int counted = state.getMobCategoryCounts().getInt(MobCategory.MONSTER);
            check(after[m] > 0 && counted == worlds, "P7: the world's own mob cap doesn't count the lattice's monsters (" + counted + " counted, "
                    + worlds + " of the world, " + after[m] + " of lattice -3)");
        } finally {
            LatticeSpawner.TEST_PLAYERS.remove(player);
            for (Entity e : latticeMobs(world)) e.discard();
        }
    }

    // ------------------------------------------------------------------ the POI bridge

    private static void villageStart(ServerLevel world) {
        villager = eighth(EntityTypes.VILLAGER.create(world, EntitySpawnReason.COMMAND), worldAt(VX + 7.5D, VY, VZ + 5.5D));
        villager.addTag(VILLAGER_TAG);
        world.addFreshEntity(villager);
        check(FrameBehaviors.isFramed(AcquirePoi.create(p -> p.is(PoiTypes.HOME), MemoryModuleType.HOME, false, Optional.empty()))
                        && !FrameBehaviors.isFramed(SetEntityLookTarget.create(EntityTypes.PLAYER, 8.0F)),
                "P7: block-and-POI behaviours (AcquirePoi) run in the frame, behaviours about entities (SetEntityLookTarget) don't");
    }

    private static <T> Optional<T> memory(Villager v, MemoryModuleType<T> type) {
        Brain<Villager> brain = v.getBrain();
        return brain.hasMemoryValue(type) ? brain.getMemory(type) : Optional.empty();
    }

    private static boolean at(LatticeLevel l, Optional<GlobalPos> memory, int[] cell) {
        return memory.isPresent() && memory.get().dimension() == l.dimension() && memory.get().pos().equals(l.levelPos(cell[0], cell[1], cell[2]));
    }

    private static BlockState state(LatticeWorld w, int[] cell) {
        return w.classify(-3, cell[0], cell[1], cell[2]).state();
    }

    /** After the night: the 1/8 villager has claimed the 1/8 bed and the 1/8 bell and sleeps in the bed. */
    private static void asleep(ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.tileAt(-3, VX, VZ);
        BlockPos head = l.levelPos(BED_HEAD[0], BED_HEAD[1], BED_HEAD[2]);
        Optional<GlobalPos> home = memory(villager, MemoryModuleType.HOME), meeting = memory(villager, MemoryModuleType.MEETING_POINT);
        PoiManager poi = l.getPoiManager();
        long taken = poi.getCountInRange(p -> p.is(PoiTypes.HOME), head, 1, PoiManager.Occupancy.IS_OCCUPIED);
        long worlds = world.getPoiManager().getCountInRange(p -> true, BlockPos.containing(worldAt(BED_HEAD[0], BED_HEAD[1], BED_HEAD[2])), 8, PoiManager.Occupancy.ANY);
        check(at(l, home, BED_HEAD) && taken == 1 && worlds == 0,
                "P7: the 1/8 villager claims the 1/8 bed: its home is the bed's position in the lattice level (" + home.map(GlobalPos::toString).orElse("none")
                        + "), the lattice's point of interest is taken (" + taken + "), the world has none there (" + worlds + ")");
        check(at(l, meeting, BELL), "P7: ... and the 1/8 bell as its meeting point (" + meeting.map(GlobalPos::toString).orElse("none") + ")");
        Vec3 bed = worldAt(BED_HEAD[0] + 0.5D, BED_HEAD[1], BED_HEAD[2] + 0.5D);
        double off = Math.hypot(villager.getX() - bed.x, villager.getZ() - bed.z) * 8.0D, up = (villager.getY() - bed.y) * 8.0D;
        check(villager.isSleeping() && villager.getPose() == Pose.SLEEPING && villager.getSleepingPos().map(head::equals).orElse(false)
                        && state(w, BED_HEAD).getValue(AbstractBedBlock.OCCUPIED) && off < 0.5D && up > 0.4D && up < 0.8D,
                "P7: at night it walks to the bed in its frame and sleeps in it: sleeping " + villager.isSleeping() + " at " + villager.getSleepingPos()
                        + ", the bed occupied " + state(w, BED_HEAD) + ", lying " + off + " fine blocks from the bed's centre and " + up + " above its floor");
        check(villager.level() == world && Bodies.size(villager) == 0.125D, "P7: ... while living in the world at size 1/8");
        gulliverblocks.GulliverBlocks.LOGGER.info("selftest note P7 night: chunk entity-ticking at place tick {}, the villager's first tick at {} ({} ticks lived), bed claimed at {}, asleep at {}",
                ticking, firstTick, villager.tickCount, homeAt, asleepAt);
    }

    /** After the morning: it got up (the bed is free again). */
    private static void awake(LatticeWorld w) {
        check(!villager.isSleeping() && villager.getPose() != Pose.SLEEPING && !state(w, BED_HEAD).getValue(AbstractBedBlock.OCCUPIED)
                        && memory(villager, MemoryModuleType.LAST_WOKEN).isPresent(),
                "P7: in the morning the 1/8 villager gets up and the 1/8 bed is free (" + villager.isSleeping() + ", " + state(w, BED_HEAD) + ")");
    }

    /** By day: it went to the 1/8 fletching table, took the job, and works there. */
    private static void work(ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.tileAt(-3, VX, VZ);
        Optional<GlobalPos> job = memory(villager, MemoryModuleType.JOB_SITE);
        check(at(l, job, TABLE) && villager.getVillagerData().profession().is(VillagerProfession.FLETCHER),
                "P7: by day the 1/8 villager walks to the 1/8 fletching table and takes the job (job site " + job.map(GlobalPos::toString).orElse("none")
                        + ", " + villager.getVillagerData().profession().getRegisteredName() + ")");
        // working is vanilla's WorkAtPoi, started here (the brain starts it at random): within 1.73 frame blocks of the table
        Vec3 beside = worldAt(TABLE[0] + 1.5D, VY, TABLE[2] + 0.5D), away = worldAt(TABLE[0] + 5.5D, VY, TABLE[2] + 0.5D);
        long now = world.getGameTime();
        villager.getNavigation().stop();
        villager.snapTo(away.x, away.y, away.z, 0.0F, 0.0F);
        boolean tooFar = false;
        for (int i = 0; i < 64 && !tooFar; i++) tooFar = new WorkAtPoi().tryStart(world, villager, now);
        villager.snapTo(beside.x, beside.y, beside.z, 0.0F, 0.0F);
        boolean worked = false;
        for (int i = 0; i < 64 && !worked; i++) worked = new WorkAtPoi().tryStart(world, villager, now);
        Optional<PositionTracker> look = memory(villager, MemoryModuleType.LOOK_TARGET);
        Vec3 table = worldAt(TABLE[0] + 0.5D, TABLE[1] + 0.5D, TABLE[2] + 0.5D);
        check(worked && !tooFar,
                "P7: ... and works at it from one frame block away, not from five (0.6 world blocks, within vanilla's 1.73 in world units): " + worked + ", " + tooFar);
        check(look.isPresent() && look.get().currentPosition().distanceTo(table) < 1e-9 && villager.level() == world,
                "P7: ... looking at the table: a target made in the frame is its world position outside ("
                        + look.map(t -> t.currentPosition().toString()).orElse("none") + ", want " + table + ")");
    }

    /** The village calls a golem: it appears on the lattice's blocks, 1/8. */
    private static void golem(ServerLevel world) {
        long now = world.getGameTime();
        for (int i = 0; i < 50 && golems(world).isEmpty(); i++) villager.spawnGolemIfNeeded(world, now, 1);
        List<Entity> golems = golems(world);
        boolean ok = golems.size() == 1;
        for (Entity e : golems) {
            double fx = e.getX() * 8.0D, fz = e.getZ() * 8.0D;
            ok &= Bodies.size(e) == 0.125D && fx > VX - 1 && fx < VX + 17 && fz > VZ - 1 && fz < VZ + 17 && e.getY() * 8.0D >= VY - 1e-6;
        }
        check(ok, "P7: the 1/8 villager's village calls an iron golem into its frame: one 1/8 golem on the village's 1/8 blocks (" + golems.size()
                + (golems.isEmpty() ? "" : ", at " + golems.get(0).position().scale(8.0D)) + ")");
        for (Entity e : golems) e.discard();
    }

    private static List<Entity> golems(ServerLevel world) {
        List<Entity> out = new ArrayList<>();
        for (Entity e : latticeMobs(world)) if (e instanceof IronGolem) out.add(e);
        return out;
    }

    /** After the restart: the villager still knows its 1/8 bed, bell and job, and the lattice still holds its claims. */
    private static void restored(ServerLevel world, LatticeWorld w) {
        Villager found = null;
        for (Entity e : world.getAllEntities()) if (e instanceof Villager v && e.entityTags().contains(VILLAGER_TAG)) found = v;
        LatticeLevel l = w.tileAt(-3, VX, VZ);
        boolean ok = found != null && l != null;
        String what = "no villager";
        if (ok) {
            Optional<GlobalPos> home = memory(found, MemoryModuleType.HOME), job = memory(found, MemoryModuleType.JOB_SITE),
                    meeting = memory(found, MemoryModuleType.MEETING_POINT);
            long taken = l.getPoiManager().getCountInRange(p -> p.is(PoiTypes.HOME), l.levelPos(BED_HEAD[0], BED_HEAD[1], BED_HEAD[2]), 1,
                    PoiManager.Occupancy.IS_OCCUPIED);
            ok = at(l, home, BED_HEAD) && at(l, job, TABLE) && at(l, meeting, BELL) && taken == 1
                    && found.getVillagerData().profession().is(VillagerProfession.FLETCHER);
            what = "home " + home.map(GlobalPos::toString).orElse("none") + ", job " + job.map(GlobalPos::toString).orElse("none") + ", bed taken " + taken;
            found.discard();
        }
        check(ok, "P7: after the restart the villager still has its 1/8 bed, bell and job in the lattice level, and the bed is still claimed (" + what + ")");
    }
}
