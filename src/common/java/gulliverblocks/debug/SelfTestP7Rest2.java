package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.life.LatticeSpawner;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.HarvestFarmland;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SecondaryPoiSensor;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static gulliverblocks.debug.SelfTest.check;

/**
 * P7 rest 2 self-test (round 4, D191-D193): a mob of lattice k despawns by
 * vanilla's distances in lattice blocks; a 1/8 farmer finds 1/8 farmland,
 * harvests the ripe 1/8 wheat and replants; a 1/8 zombie falling onto 1/8
 * farmland tramples it and a 1/8 chicken doesn't; a 1/8 village with five
 * claimed 1/8 beds gets 1/8 cats (D194). After the restart the
 * replanted wheat and the trampled dirt are still there. Area index 10.
 */
public final class SelfTestP7Rest2 implements SelfTestPart {
    private static final int O = SelfTestPart.origin(10), Y = 104;
    private static final Box AREA = new Box(O - 8, Y - 4, O - 8, O + 24, Y + 8, O + 24);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final int F = O << 3, FY = Y << 3;
    /** Three 1/8 farmland blocks in a row on the world's floor; ripe wheat on the first, young wheat on the others. */
    private static final int FARM_X = F + 8, FARM_Z = F + 8;
    /** Two lone 1/8 farmland blocks: a 1/8 zombie falls on the first, a 1/8 chicken on the second. */
    private static final int TRAMPLE_X = F + 40, CONTROL_X = F + 56, TRAMPLE_Z = F + 8;
    private static final double FARMLAND_TOP = 0.9375D;
    /** A 12 x 10 floor of 1/8 stone with five 1/8 beds on it (cats). */
    private static final int CAT_X = F + 80, CAT_Z = F + 40;

    @Override
    public String name() {
        return "P7 rest 2";
    }

    private static Mob faller, light;
    private static int trampledAt = -1;

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
        if (t == 1) {
            prepare(world, w);
        } else if (t == 20) {
            despawn(server, world);
            farmer(world, w);
            cats(world, w);
            faller = drop(world, EntityTypes.ZOMBIE.create(world, EntitySpawnReason.COMMAND), TRAMPLE_X);
            light = drop(world, EntityTypes.CHICKEN.create(world, EntitySpawnReason.COMMAND), CONTROL_X);
        } else if (t > 20 && faller != null) {
            // checked when both have landed, at the latest at tick 200 (bodies tick once their chunks do)
            if (trampledAt < 0 && state(w, TRAMPLE_X, FY, TRAMPLE_Z).is(Blocks.DIRT)) trampledAt = t;
            if (trampledAt >= 0 && light.onGround() && t >= trampledAt + 5 || t == 200) trampled(w);
        } else if (t == 470) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
        if (t == 0) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        } else if (t == 60) {
            BlockState crop = state(w, FARM_X, FY + 1, FARM_Z), soil = state(w, FARM_X, FY, FARM_Z), dirt = state(w, TRAMPLE_X, FY, TRAMPLE_Z);
            check(crop.getBlock() == Blocks.WHEAT && soil.getBlock() instanceof FarmlandBlock && dirt.is(Blocks.DIRT),
                    "P7 rest 2: after the restart the wheat the 1/8 farmer planted stands on its 1/8 farmland and the trampled 1/8 farmland is dirt ("
                            + crop + ", " + soil + ", " + dirt + ")");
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
        BlockState farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
        CropBlock wheat = (CropBlock) Blocks.WHEAT;
        int placed = 0, wanted = 0;
        for (int i = 0; i < 3; i++) {
            wanted += 2;
            if (w.place(-3, FARM_X + i, FY, FARM_Z, farmland, false) == null) placed++;
            if (w.place(-3, FARM_X + i, FY + 1, FARM_Z, wheat.getStateForAge(i == 0 ? CropBlock.MAX_AGE : 0), false) == null) placed++;
        }
        for (int x : new int[] {TRAMPLE_X, CONTROL_X}) {
            wanted++;
            if (w.place(-3, x, FY, TRAMPLE_Z, farmland, false) == null) placed++;
        }
        BlockState bed = Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
        for (int x = 0; x < 12; x++)
            for (int z = 0; z < 10; z++) {
                wanted++;
                if (w.place(-3, CAT_X + x, FY, CAT_Z + z, STONE, false) == null) placed++;
            }
        for (int i = 0; i < 5; i++) {
            wanted += 2;
            if (w.place(-3, CAT_X + 1, FY + 1, CAT_Z + 2 * i, bed.setValue(net.minecraft.world.level.block.AbstractBedBlock.PART,
                    net.minecraft.world.level.block.state.properties.BedPart.FOOT), false) == null) placed++;
            if (w.place(-3, CAT_X + 2, FY + 1, CAT_Z + 2 * i, bed.setValue(net.minecraft.world.level.block.AbstractBedBlock.PART,
                    net.minecraft.world.level.block.state.properties.BedPart.HEAD), false) == null) placed++;
        }
        check(placed == wanted, "P7 rest 2: the 1/8 field and the two lone 1/8 farmland blocks are built with the octree (" + placed + " of " + wanted + ")");
        SelfTest.noViolations(w, AREA, "P7 rest 2 fixtures leave a valid tree");
    }

    private static BlockState state(LatticeWorld w, int x, int y, int z) {
        return w.classify(-3, x, y, z).state();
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

    // ------------------------------------------------------------------ despawn distances per lattice (D191)

    private static boolean despawns(ServerLevel world, ServerPlayer player, int home, double size, double away) {
        Mob z = EntityTypes.ZOMBIE.create(world, EntitySpawnReason.COMMAND);
        if (size != 1.0D) Bodies.setTestSize(z, size);
        if (home != 0) z.addTag(Exporter.HOME + home);
        z.snapTo(player.getX() + away, player.getY(), player.getZ(), 0.0F, 0.0F);
        z.checkDespawn();
        return z.isRemoved();
    }

    private static void despawn(MinecraftServer server, ServerLevel world) {
        ServerPlayer player = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gulliver_blocks_r4l".getBytes()), "gb_r4l"),
                ClientInformation.createDefault());
        player.setPos(O + 8.0D, Y, O + 16.0D);
        LatticeSpawner.TEST_PLAYERS.add(player);
        try {
            boolean fineFar = despawns(world, player, -3, 0.125D, 20.0D), fineNear = despawns(world, player, -3, 0.125D, 10.0D);
            check(fineFar && !fineNear, "P7 rest 2: a mob of lattice -3 despawns by distances in its own blocks: gone 160 lattice blocks (20 world blocks) from the player "
                    + fineFar + ", kept at 80 (10 world blocks) " + !fineNear);
            boolean coarseFar = despawns(world, player, 1, 2.0D, 300.0D), coarseNear = despawns(world, player, 1, 2.0D, 200.0D);
            check(coarseFar && !coarseNear, "P7 rest 2: ... and one of lattice 1: gone 150 lattice blocks (300 world blocks) away " + coarseFar
                    + ", kept at 100 (200 world blocks) " + !coarseNear);
            boolean worldFar = despawns(world, player, 0, 1.0D, 130.0D), worldNear = despawns(world, player, 0, 1.0D, 20.0D);
            check(worldFar && !worldNear, "P7 rest 2: ... while a mob of the world keeps vanilla's: gone 130 blocks away " + worldFar + ", kept at 20 " + !worldNear);
        } finally {
            LatticeSpawner.TEST_PLAYERS.remove(player);
        }
    }

    // ------------------------------------------------------------------ farmers (D192)

    private static void farmer(ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.tileAt(-3, FARM_X, FARM_Z);
        Villager v = eighth(EntityTypes.VILLAGER.create(world, EntitySpawnReason.COMMAND), worldAt(FARM_X + 0.5D, FY + FARMLAND_TOP, FARM_Z + 0.5D));
        v.setNoAi(true);
        v.setVillagerData(v.getVillagerData().withProfession(world.registryAccess(), VillagerProfession.FARMER));
        v.getInventory().addItem(new ItemStack(Items.WHEAT_SEEDS, 4));
        world.addFreshEntity(v);

        // the sensor scans at most every 40th call
        SecondaryPoiSensor sensor = new SecondaryPoiSensor();
        for (int i = 0; i < 41; i++) sensor.tick(world, v);
        Optional<List<GlobalPos>> sites = v.getBrain().hasMemoryValue(MemoryModuleType.SECONDARY_JOB_SITE)
                ? v.getBrain().getMemory(MemoryModuleType.SECONDARY_JOB_SITE) : Optional.empty();
        boolean all = sites.isPresent() && sites.get().size() == 3;
        if (all) for (GlobalPos g : sites.get()) all &= g.dimension() == l.dimension() && g.pos().getY() == l.levelPos(FARM_X, FY, FARM_Z).getY();
        check(all && sites.get().contains(GlobalPos.of(l.dimension(), l.levelPos(FARM_X, FY, FARM_Z))),
                "P7 rest 2: a 1/8 farmer's secondary job sites are the 1/8 farmland around it, as positions of the lattice level ("
                        + sites.map(List::toString).orElse("none") + ")");

        // harvesting is vanilla's HarvestFarmland, started here (the brain starts it at random)
        HarvestFarmland harvest = new HarvestFarmland();
        long now = world.getGameTime();
        boolean started = harvest.tryStart(world, v, now);
        harvest.tickOrStop(world, v, now + 1);
        BlockState cut = state(w, FARM_X, FY + 1, FARM_Z);
        AABB around = new AABB(v.position(), v.position()).inflate(1.0D);
        List<ItemEntity> drops = world.getEntitiesOfClass(ItemEntity.class, around, e -> true);
        check(started && cut.isAir() && !drops.isEmpty(), "P7 rest 2: the 1/8 farmer harvests the ripe 1/8 wheat it stands in: started " + started + ", the crop is "
                + cut + ", " + drops.size() + " drops in the world beside it");
        harvest.tickOrStop(world, v, now + 2);
        BlockState sown = state(w, FARM_X, FY + 1, FARM_Z);
        int seeds = v.getInventory().countItem(Items.WHEAT_SEEDS);
        check(sown.getBlock() == Blocks.WHEAT && sown.getValue(CropBlock.AGE) == 0 && seeds == 3 && world.getBlockState(BlockPos.containing(v.position())).getBlock() != Blocks.WHEAT,
                "P7 rest 2: ... and sows one of its seeds on the 1/8 farmland (" + sown + ", " + seeds + " of 4 seeds left)");
        harvest.doStop(world, v, now + 3);
        for (ItemEntity e : drops) e.discard();
        v.discard();
    }

    // ------------------------------------------------------------------ cats of a lattice village (D194)

    private static List<net.minecraft.world.entity.animal.feline.Cat> catsOf(ServerLevel world) {
        return world.getEntitiesOfClass(net.minecraft.world.entity.animal.feline.Cat.class,
                new AABB(O - 8, Y - 4, O - 8, O + 24, Y + 8, O + 24), c -> Exporter.home(c) == -3);
    }

    private static void cats(ServerLevel world, LatticeWorld w) {
        LatticeLevel l = w.tileAt(-3, CAT_X, CAT_Z);
        BlockPos spot = l.levelPos(CAT_X + 8, FY + 1, CAT_Z + 4), field = l.levelPos(FARM_X + 1, FY + 1, FARM_Z);
        boolean unclaimed = gulliverblocks.life.LatticeLife.cat(l, spot.getX(), spot.getZ());
        net.minecraft.world.entity.ai.village.poi.PoiManager poi = l.getPoiManager();
        int taken = 0;
        for (int i = 0; i < 5; i++) {
            BlockPos head = l.levelPos(CAT_X + 2, FY + 1, CAT_Z + 2 * i);
            if (poi.take(p -> p.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME), (h, pos) -> pos.equals(head), head, 1).isPresent()) taken++;
        }
        int spawned = 0;
        for (int i = 0; i < 8; i++) if (gulliverblocks.life.LatticeLife.cat(l, spot.getX(), spot.getZ())) spawned++;
        List<net.minecraft.world.entity.animal.feline.Cat> cats = catsOf(world);
        boolean sized = !cats.isEmpty();
        for (net.minecraft.world.entity.animal.feline.Cat c : cats) {
            sized &= Bodies.size(c) == 0.125D && c.level() == world && Math.abs(c.getY() * 8.0D - (FY + 1)) < 1e-6
                    && c.getX() * 8.0D > CAT_X && c.getX() * 8.0D < CAT_X + 12;
        }
        check(!unclaimed && taken == 5 && spawned == 5 && cats.size() == 5 && sized,
                "P7 rest 2: a 1/8 village gets 1/8 cats by vanilla's rule in its lattice: none with unclaimed beds (" + unclaimed + "), with five claimed beds ("
                        + taken + ") one per attempt up to five (" + spawned + " in 8 attempts, " + cats.size() + " in the world with home -3, 1/8 on the village floor " + sized + ")");
        boolean elsewhere = gulliverblocks.life.LatticeLife.cat(l, field.getX() + 60, field.getZ() + 300)
                || gulliverblocks.life.LatticeLife.cat(l, l.levelPos(CAT_X + 30, FY, CAT_Z + 4).getX(), spot.getZ());
        check(!elsewhere && catsOf(world).size() == 5, "P7 rest 2: ... and none off the lattice's own blocks (" + elsewhere + ")");
        for (net.minecraft.world.entity.animal.feline.Cat c : cats) c.discard();
    }

    // ------------------------------------------------------------------ trampling (D193)

    private static Mob drop(ServerLevel world, Mob mob, int x) {
        eighth(mob, worldAt(x + 0.5D, FY + FARMLAND_TOP + 2.5D, TRAMPLE_Z + 0.5D));
        mob.getGoalSelector().removeAllGoals(g -> true);
        world.addFreshEntity(mob);
        return mob;
    }

    private static void trampled(LatticeWorld w) {
        BlockState under = state(w, TRAMPLE_X, FY, TRAMPLE_Z), control = state(w, CONTROL_X, FY, TRAMPLE_Z);
        check(under.is(Blocks.DIRT) && faller.onGround(), "P7 rest 2: a 1/8 zombie falling 2.5 of its blocks onto 1/8 farmland tramples it (" + under
                + ", at place tick " + trampledAt + ", " + faller.tickCount + " ticks lived)");
        check(control.getBlock() instanceof FarmlandBlock && light.onGround(), "P7 rest 2: ... and a 1/8 chicken doesn't: vanilla's size rule, in the body's frame ("
                + control + ", on the ground " + light.onGround() + ")");
        faller.discard();
        light.discard();
        faller = null;
        light = null;
    }
}
