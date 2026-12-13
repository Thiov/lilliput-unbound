package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.PrimedTntAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static gulliverblocks.debug.SelfTest.check;

/**
 * P5 self-test (DESIGN.md 8, 6.5, 12.5): entity export, explosions per
 * lattice, conserved fluids and fine pistons at the seams, on the real
 * levels of a dedicated server. Area index 2.
 */
public final class SelfTestP5 implements SelfTestPart {
    private static final int O = SelfTestPart.origin(2), Y = 104;
    private static final Box AREA = new Box(O - 8, Y - 4, O - 8, O + 72, Y + 8, O + 16);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    /** Explosion centre and its fixtures. */
    private static final int EX = O + 20;
    /** World lava source a 1/8 bucket takes from. */
    private static final int LX = O + 30;
    /** Split cells with a 1/8 floor between two lava sources and two water sources. */
    private static final int MX = O + 40, WX = O + 46;
    /** Fine pistons: against a normal stone, and into normal air. */
    private static final int PX = O + 52, QX = O + 58;
    /** A 2x piston (2x cells). */
    private static final int BX = (O + 60) >> 1, BZ = (O + 8) >> 1;
    /** Normal pistons pushing split cells. */
    private static final int RX = O + 2, RZ = O + 12;
    /** A 1/2 piston (1/2 cells), in world cell O + 30 of row RZ. */
    private static final int HX = (O + 30) << 1;
    /** A sticky piston pulling a split cell back. */
    private static final int SX = O + 22;

    @Override
    public String name() {
        return "P5";
    }

    /** The harness's place tick at which this part's own tick 1 was; -1 while its chunks don't tick their entities yet. */
    private int start = -1;
    private static final int READY_BY = 200;

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        // Tick 0 is the main test's registration check (an empty 1/8 tile 0 0): start at tick 1.
        if (tick == 1) {
            prepare(world, w);
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), O + 60, true); // round 3's part of it, too
        }
        if (tick < 1) {
            SelfTestP5R3.place(server, world, w, tick);
            return;
        }
        // The exports below are looked up right after they were added: the chunks' entity sections must be open (D519).
        if (start < 0) {
            boolean ready = SelfTest.entitiesTick(world, AREA.minX(), AREA.minZ(), AREA.maxX(), O + 60);
            if (!ready && tick <= READY_BY) return;
            if (!ready) check(false, "P5: its chunks tick entities " + READY_BY + " ticks after they were forced");
            if (tick > 1) gulliverblocks.GulliverBlocks.LOGGER.info("selftest P5 waited until place tick {} for its chunks", tick);
            start = tick;
        }
        int t = tick - start + 1;
        if (t == 1) {
            export(world, w);
            explosionSetup(world, w);
            fluidSetup(world, w);
            pistonSetup(world, w);
            boneMeal(world, w);
            SelfTest.noViolations(w, AREA, "P5 fixtures leave a valid tree");
        } else if (t == 3) {
            world.explode(null, EX + 0.5, Y + 0.5, O + 0.5, 4.0F, Level.ExplosionInteraction.TNT);
            // The shells around the 1/8 floors exist now: a change next to them lets the coarse fluid flow in.
            fine(w).updateNeighborsAt(fpos(w, MX << 3, (Y << 3) + 1, O << 3), Blocks.AIR);
            fine(w).updateNeighborsAt(fpos(w, WX << 3, (Y << 3) + 1, O << 3), Blocks.AIR);
            power(w);
        } else if (t == 5) {
            explosionCheck(world, w);
        } else if (t == 7) {
            fineExplosion(world, w);
        } else if (t == 21) {
            pistonCheck(world, w);
            check(world.getBlockState(new BlockPos(SX + 2, Y, RZ)).getBlock() == GBBlocks.SPLIT, "P5: a sticky piston pushes a split cell");
            world.setBlock(new BlockPos(SX - 1, Y, RZ), AIR, Block.UPDATE_ALL);
        } else if (t == 41) {
            int back = 0;
            for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) if (w.classify(-3, ((SX + 1) << 3) + dx, Y << 3, (RZ << 3) + dz).state().is(Blocks.STONE)) back++;
            check(world.getBlockState(new BlockPos(SX + 1, Y, RZ)).getBlock() == GBBlocks.SPLIT && back == 64 && world.getBlockState(new BlockPos(SX + 2, Y, RZ)).isAir(),
                    "P5: ... and pulls it back when unpowered (" + back + " of 64)");
            SelfTest.noViolations(w, new Box(SX - 1, Y - 1, RZ - 1, SX + 4, Y + 2, RZ + 2), "P5: the sticky pull leaves a valid tree");
        } else if (t == 121) {
            fluidCheck(world, w, false);
            SelfTest.noViolations(w, AREA, "P5 area valid after 120 ticks");
        } else if (t == 470) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
        SelfTestP5R3.place(server, world, w, t);
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
        if (t == 0) SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        if (t == 20) {
            fluidCheck(world, w, true);
            BlockState piston = stateAt(w, (QX << 3) + 6, Y << 3, O << 3);
            check(piston.getBlock() == Blocks.PISTON && piston.getValue(PistonBaseBlock.EXTENDED), "P5: the 1/8 piston is still extended after the restart (" + piston + ")");
            SelfTest.noViolations(w, AREA, "P5 area valid after the restart");
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
        SelfTestP5R3.verify(world, w, t);
    }

    // ------------------------------------------------------------------ helpers

    private static LatticeLevel fine(LatticeWorld w) {
        return w.levelOrCreate(-3, O << 3, O << 3);
    }

    private static BlockPos fpos(LatticeWorld w, int x, int y, int z) {
        return w.tileAt(-3, x, z).levelPos(x, y, z);
    }

    private static BlockState stateAt(LatticeWorld w, int x, int y, int z) {
        return fine(w).getBlockState(fpos(w, x, y, z));
    }

    private static void prepare(ServerLevel world, LatticeWorld w) {
        SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = AREA.minX(); x < AREA.maxX(); x++)
            for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                for (int y = AREA.minY(); y < AREA.maxY(); y++)
                    world.setBlock(p.set(x, y, z), y == Y - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
        fine(w);
        w.latticeOrCreate(1);
    }

    private static void enclose(ServerLevel world, int x, int z, Direction open1, Direction open2) {
        BlockPos c = new BlockPos(x, Y, z);
        for (Direction d : Direction.values()) {
            if (d == open1 || d == open2) continue;
            world.setBlock(c.relative(d), STONE, Block.UPDATE_CLIENTS);
        }
    }

    // ------------------------------------------------------------------ 8.1 export

    private static void export(ServerLevel world, LatticeWorld w) {
        LatticeLevel fine = fine(w);
        int ax = (O << 3) + 3, ay = (Y << 3) + 3, az = (O << 3) + 3;
        BlockPos lp = fpos(w, ax, ay, az);

        ItemEntity item = new ItemEntity(fine, lp.getX() + 0.5, lp.getY() + 0.5, lp.getZ() + 0.5, new ItemStack(Items.STONE), 0.8, 0.0, 0.0);
        boolean added = fine.addFreshEntity(item);
        Vec3 want = new Vec3((ax + 0.5) / 8, (ay + 0.5) / 8, (az + 0.5) / 8);
        check(added && item.level() == world && world.getEntity(item.getUUID()) == item && item.position().distanceTo(want) < 1e-6,
                "P5: an item added to the 1/8 lattice is exported to the world at the mapped position (" + item.position() + ", want " + want + ")");
        check(ItemScale.of(item.getItem()) == -3 && Math.abs(item.getDeltaMovement().x - 0.1) < 1e-9 && Exporter.home(item) == -3,
                "P5: the exported item is a 1/8 item, its velocity x 1/8, home -3 (" + ItemScale.of(item.getItem()) + ", " + item.getDeltaMovement() + ")");
        item.discard();

        // A broken 1/8 stone drops a 1/8 cobblestone in the world.
        int bx = (O << 3) + 12;
        check(w.place(-3, bx, ay, az, STONE, false) == null, "P5: place a 1/8 stone to break");
        fine.destroyBlock(fpos(w, bx, ay, az), true);
        List<ItemEntity> drops = world.getEntitiesOfClass(ItemEntity.class, new AABB(new Vec3(bx / 8.0, ay / 8.0, az / 8.0), new Vec3(bx / 8.0, ay / 8.0, az / 8.0)).inflate(1.0));
        boolean scaled = !drops.isEmpty();
        for (ItemEntity d : drops) {
            scaled &= ItemScale.of(d.getItem()) == -3 && d.getItem().is(Items.COBBLESTONE);
            d.discard();
        }
        check(scaled && w.classify(-3, bx, ay, az).state().isAir(), "P5: a broken 1/8 stone drops a 1/8 cobblestone into the world (" + drops.size() + " drops)");

        // XP is volume: x 2^(3k).
        Vec3 xpAt = new Vec3(O + 4.5, Y + 0.5, O + 8.5);
        Vec3 xpLevel = Exporter.toLevel(fine, xpAt);
        fine.addFreshEntity(new ExperienceOrb(fine, xpLevel.x, xpLevel.y, xpLevel.z, 1024));
        LatticeLevel big = w.latticeOrCreate(1);
        Vec3 xpAt2 = new Vec3(O + 12.5, Y + 0.5, O + 8.5);
        Vec3 xpLevel2 = Exporter.toLevel(big, xpAt2);
        big.addFreshEntity(new ExperienceOrb(big, xpLevel2.x, xpLevel2.y, xpLevel2.z, 3));
        int fineXp = xp(world, xpAt), bigXp = xp(world, xpAt2);
        check(fineXp == 2 && bigXp == 24, "P5: XP is volume: 1024 at 1/8 gives 2, 3 at 2x gives 24 (" + fineXp + ", " + bigXp + ")");

        // A mob from a 1/8 spawner is a 1/8 mob in the world.
        Pig pig = net.minecraft.world.entity.EntityTypes.PIG.create(fine, EntitySpawnReason.SPAWNER);
        pig.snapTo(lp.getX() + 0.5, lp.getY(), lp.getZ() + 0.5, 0.0F, 0.0F);
        boolean mob = fine.addFreshEntity(pig);
        Entity there = world.getEntity(pig.getUUID());
        check(mob && there instanceof Pig && there.level() == world && Exporter.home(there) == -3 && Math.abs(Bodies.size(there) - 0.125) < 1e-9
                        && there.position().distanceTo(new Vec3((ax + 0.5) / 8, ay / 8.0, (az + 0.5) / 8)) < 1e-6,
                "P5: a mob spawned at 1/8 is a 1/8 pig in the world (" + there + ", size " + (there == null ? 0 : Bodies.size(there)) + ")");
        if (there != null) there.discard();

        // TNT: power x 2^k in world units.
        PrimedTnt tnt = new PrimedTnt(fine, lp.getX() + 0.5, lp.getY(), lp.getZ() + 0.5, null);
        fine.addFreshEntity(tnt);
        float power = ((PrimedTntAccessor) tnt).gb$power();
        check(tnt.level() == world && Math.abs(power - 0.5F) < 1e-6 && Exporter.home(tnt) == -3,
                "P5: a 1/8 primed TNT is exported with world power 0.5 and home -3 (" + power + ")");
        tnt.discard();

        // A falling 1/8 sand carries its home lattice for its landing (P3).
        int sx = (O << 3) + 20;
        check(w.place(-3, sx, ay, az, Blocks.SAND.defaultBlockState(), false) == null, "P5: place a 1/8 sand");
        FallingBlockEntity sand = FallingBlockEntity.fall(fine, fpos(w, sx, ay, az), Blocks.SAND.defaultBlockState());
        check(sand.level() == world && Exporter.home(sand) == -3 && sand.getBlockState().is(Blocks.SAND) && w.classify(-3, sx, ay, az).state().isAir(),
                "P5: a falling 1/8 sand is a falling block in the world with home -3");
        sand.discard();
    }

    private static int xp(ServerLevel world, Vec3 at) {
        int sum = 0;
        for (ExperienceOrb orb : world.getEntitiesOfClass(ExperienceOrb.class, new AABB(at, at).inflate(1.5))) {
            sum += orb.getValue() * ((gulliverblocks.mixin.ExperienceOrbAccessor) orb).gb$count();
            orb.discard();
        }
        return sum;
    }

    // ------------------------------------------------------------------ 8.5 explosions

    private static void explosionSetup(ServerLevel world, LatticeWorld w) {
        // 1/8 stones close to the centre, one shielded by a normal obsidian wall.
        boolean ok = true;
        for (int i = 0; i < 27; i++) ok &= w.place(-3, ((EX + 1) << 3) + 2 + i % 3, (Y << 3) + 2 + i / 3 % 3, (O << 3) + 2 + i / 9, STONE, false) == null;
        for (int dy = -1; dy <= 1; dy++)
            for (int dz = -1; dz <= 1; dz++) world.setBlock(new BlockPos(EX - 2, Y + dy, O + dz), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
        ok &= w.place(-3, ((EX - 3) << 3) + 7, (Y << 3) + 3, (O << 3) + 3, STONE, false) == null;
        // A 2x glass (breaks at 2x power 2) and a 2x obsidian (doesn't).
        ok &= w.place(1, (EX + 2) >> 1, Y >> 1, (O + 2) >> 1, Blocks.GLASS.defaultBlockState(), false) == null;
        ok &= w.place(1, (EX - 6) >> 1, Y >> 1, O >> 1, Blocks.OBSIDIAN.defaultBlockState(), false) == null;
        check(ok, "P5: build the explosion fixtures (1/8 stones, obsidian wall, 2x glass and obsidian)");
    }

    private static void explosionCheck(ServerLevel world, LatticeWorld w) {
        int gone = 0;
        for (int i = 0; i < 27; i++)
            if (w.classify(-3, ((EX + 1) << 3) + 2 + i % 3, (Y << 3) + 2 + i / 3 % 3, (O << 3) + 2 + i / 9).state().isAir()) gone++;
        check(gone >= 14, "P5: a normal TNT (P 4) shreds a cube of 1/8 stones a block away (P 32 at 1/8): " + gone + " of 27");
        Info<BlockState> shielded = w.classify(-3, ((EX - 3) << 3) + 7, (Y << 3) + 3, (O << 3) + 3);
        check(shielded.kind() == Kind.REAL && shielded.state().is(Blocks.STONE), "P5: a 1/8 stone behind a normal obsidian wall survives (" + shielded + ")");
        check(world.getBlockState(new BlockPos(EX - 2, Y, O)).is(Blocks.OBSIDIAN), "P5: the obsidian wall stands");
        Info<BlockState> glass = w.classify(1, (EX + 2) >> 1, Y >> 1, (O + 2) >> 1);
        check(glass.state().isAir() && world.getBlockState(new BlockPos(EX + 2, Y, O + 2)).isAir(),
                "P5: the 2x glass next to it breaks in the 2x pass (P 2) and uncovers the world (" + glass + ")");
        Info<BlockState> obs = w.classify(1, (EX - 6) >> 1, Y >> 1, O >> 1);
        check(obs.state().is(Blocks.OBSIDIAN) && world.getBlockState(new BlockPos(EX - 6, Y, O)).getBlock() == GBBlocks.COVER,
                "P5: the 2x obsidian stays, covers and all (" + obs + ")");
        SelfTest.noViolations(w, new Box(EX - 8, Y - 2, O - 2, EX + 8, Y + 4, O + 4), "P5: the explosion leaves a valid tree");
    }

    /** An explosion inside a lattice also runs in the world at power x 2^k, where it hits entities (once). */
    private static void fineExplosion(ServerLevel world, LatticeWorld w) {
        int fx = O + 64, fz = O + 4;
        boolean ok = w.place(-3, (fx << 3) + 6, (Y << 3) + 4, (fz << 3) + 4, STONE, false) == null;
        Pig pig = net.minecraft.world.entity.EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        pig.snapTo(fx + 0.5, Y, fz + 1.2, 0.0F, 0.0F);
        ok &= world.addFreshEntity(pig);
        float before = pig.getHealth();
        LatticeLevel fine = fine(w);
        Vec3 c = Exporter.toLevel(fine, new Vec3(fx + 0.5, Y + 0.5, fz + 0.5));
        fine.explode(null, c.x, c.y, c.z, 4.0F, Level.ExplosionInteraction.BLOCK);
        check(ok && w.classify(-3, (fx << 3) + 6, (Y << 3) + 4, (fz << 3) + 4).state().isAir() && pig.getHealth() < before,
                "P5: a P 4 explosion in the 1/8 lattice shreds 1/8 stone and hurts a world pig in the world pass (P 0.5): " + before + " -> " + pig.getHealth());
        pig.discard();
    }

    // ------------------------------------------------------------------ 6.5 fluids

    private static void fluidSetup(ServerLevel world, LatticeWorld w) {
        // A world lava source, closed in; a 1/8 bucket takes one 1/8 source from it.
        world.setBlock(new BlockPos(LX, Y, O), Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
        enclose(world, LX, O, null, null);
        int hx = (LX << 3) + 3, hy = (Y << 3) + 3, hz = (O << 3) + 3;
        LatticeLevel fine = fine(w);
        BlockState slice = stateAt(w, hx, hy, hz);
        check(slice.getBlock() == GBBlocks.COVER && slice.getFluidState().isSource() && slice.getFluidState().is(Fluids.LAVA),
                "P5: the 1/8 lattice sees a normal lava source as 1/8 lava sources (" + slice + ")");
        ItemStack bucket = slice.getBlock() instanceof BucketPickup p ? p.pickupBlock(null, fine, fpos(w, hx, hy, hz), slice) : ItemStack.EMPTY;
        SelfTest.settle(w);
        Info<BlockState> hole = w.classify(-3, hx, hy, hz), sibling = w.classify(-3, hx - 1, hy, hz), far = w.classify(-3, (LX << 3) + 7, (Y << 3) + 7, (O << 3) + 7);
        check(bucket.is(Items.LAVA_BUCKET) && world.getBlockState(new BlockPos(LX, Y, O)).getBlock() == GBBlocks.SPLIT,
                "P5: a 1/8 bucket gets 1/8 lava and the normal source is split, not copied (" + bucket + ")");
        check(hole.kind() == Kind.REAL && !hole.state().getFluidState().isSource()
                        && sibling.kind() == Kind.REAL && sibling.state().getFluidState().isSource()
                        && far.kind() == Kind.COVERED && far.owner().k() == -1 && far.state().getFluidState().isSource(),
                "P5: 511 of 512 eighths stay lava sources, the taken one is gone (" + hole + ", " + sibling + ", " + far + ")");

        // A flowing normal lava presents flowing 1/8 lava, never sources.
        BlockPos f = new BlockPos(LX + 2, Y, O);
        world.setBlock(f, Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 2), Block.UPDATE_CLIENTS);
        FluidState flowing = stateAt(w, (LX + 2) << 3, Y << 3, O << 3).getFluidState();
        check(flowing.getType().isSame(Fluids.LAVA) && !flowing.isSource(), "P5: slices of a flowing normal lava are flowing 1/8 lava, not sources (" + flowing + ")");
        FluidState top = stateAt(w, (LX + 2) << 3, (Y << 3) + 7, O << 3).getFluidState();
        check(top.isEmpty(), "P5: above the flowing lava's surface the slices are empty (" + top + ")");
        world.setBlock(f, AIR, Block.UPDATE_CLIENTS);

        // A 1/8 dispenser with an empty bucket facing another normal lava source (fired in power()).
        world.setBlock(new BlockPos(LX + 4, Y, O), Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
        enclose(world, LX + 4, O, Direction.WEST, null);
        BlockState dispenser = Blocks.DISPENSER.defaultBlockState().setValue(net.minecraft.world.level.block.DispenserBlock.FACING, Direction.EAST);
        boolean placed = w.place(-3, ((LX + 3) << 3) + 7, (Y << 3) + 3, (O << 3) + 3, dispenser, false) == null;
        placed &= fine.getBlockEntity(fpos(w, ((LX + 3) << 3) + 7, (Y << 3) + 3, (O << 3) + 3)) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity;
        if (placed) ((net.minecraft.world.level.block.entity.DispenserBlockEntity) fine.getBlockEntity(fpos(w, ((LX + 3) << 3) + 7, (Y << 3) + 3, (O << 3) + 3)))
                .setItem(0, new ItemStack(Items.BUCKET));
        check(placed, "P5: a 1/8 dispenser with an empty bucket faces a normal lava source");

        // Split cells with a 1/8 floor, between two normal lava sources (and between two water sources).
        floorBetween(world, w, MX, Blocks.LAVA.defaultBlockState());
        floorBetween(world, w, WX, Blocks.WATER.defaultBlockState());
    }

    private static void floorBetween(ServerLevel world, LatticeWorld w, int x, BlockState fluid) {
        boolean ok = true;
        for (int dx = 0; dx < 8; dx++)
            for (int dz = 0; dz < 8; dz++) ok &= w.place(-3, (x << 3) + dx, Y << 3, (O << 3) + dz, STONE, false) == null;
        world.setBlock(new BlockPos(x - 1, Y, O), fluid, Block.UPDATE_CLIENTS);
        world.setBlock(new BlockPos(x, Y, O - 1), fluid, Block.UPDATE_CLIENTS);
        enclose(world, x - 1, O, Direction.EAST, null);
        enclose(world, x, O - 1, Direction.SOUTH, null);
        world.setBlock(new BlockPos(x, Y + 1, O), STONE, Block.UPDATE_CLIENTS);
        check(ok, "P5: a 1/8 stone floor between two normal " + fluid.getBlock() + " sources");
    }

    private static void fluidCheck(ServerLevel world, LatticeWorld w, boolean restarted) {
        String when = restarted ? " (after the restart)" : "";
        int hx = (LX << 3) + 3, hy = (Y << 3) + 3, hz = (O << 3) + 3;
        FluidState hole = stateAt(w, hx, hy, hz).getFluidState();
        check(!hole.isSource() && world.getBlockState(new BlockPos(LX, Y, O)).getBlock() == GBBlocks.SPLIT,
                "P5: the taken 1/8 lava never comes back as a source" + when + " (" + hole + ")");
        if (restarted) return;
        FluidState lava = stateAt(w, MX << 3, (Y << 3) + 1, O << 3).getFluidState();
        int spread = 0;
        for (int dx = 0; dx < 8; dx++)
            for (int dz = 0; dz < 8; dz++) if (stateAt(w, (MX << 3) + dx, (Y << 3) + 1, (O << 3) + dz).getFluidState().getType().isSame(Fluids.LAVA)) spread++;
        check(lava.getType().isSame(Fluids.LAVA) && !lava.isSource() && spread > 1,
                "P5: 1/8 lava flows out of normal lava sources but never becomes a source between two of them (" + lava + ", " + spread + " cells)");
        check(world.getBlockState(new BlockPos(MX - 1, Y, O)).getFluidState().isSource(), "P5: flowing out of a normal lava source costs it nothing");
        FluidState water = stateAt(w, WX << 3, (Y << 3) + 1, O << 3).getFluidState();
        check(water.getType().isSame(Fluids.WATER) && water.isSource(), "P5: water stays vanilla: 1/8 water between two normal water sources becomes a source (" + water + ")");
    }

    // ------------------------------------------------------------------ Appendix B

    private static void boneMeal(ServerLevel world, LatticeWorld w) {
        int bx = O + 66;
        world.setBlock(new BlockPos(bx, Y - 1, O), Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_CLIENTS);
        world.setBlock(new BlockPos(bx, Y, O), Blocks.WHEAT.defaultBlockState(), Block.UPDATE_CLIENTS);
        LatticeLevel half = w.levelOrCreate(-1, bx << 1, O << 1);
        BlockPos hp = half.levelPos(bx << 1, Y << 1, O << 1);
        BlockState slice = half.getBlockState(hp);
        int applied = 0;
        for (int i = 0; i < 64; i++) if (net.minecraft.world.item.BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), half, hp)) applied++;
        BlockState wheat = world.getBlockState(new BlockPos(bx, Y, O));
        check(slice.getBlock() == GBBlocks.COVER && wheat.is(Blocks.WHEAT) && wheat.getValue(net.minecraft.world.level.block.CropBlock.AGE) > 0 && applied > 0,
                "P5: 1/2 bone meal on a normal wheat's slice grows the wheat with chance 1/8 (" + applied + " applied, " + wheat + ")");
        BlockPos sp = half.levelPos((bx + 2) << 1, Y << 1, O << 1);
        world.setBlock(new BlockPos(bx + 2, Y, O), STONE, Block.UPDATE_CLIENTS);
        check(!net.minecraft.world.item.BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), half, sp), "P5: bone meal on a normal stone's slice does nothing");

        // A 1/2 fire on a normal hay block: the wool catches fire in the world (burn odds 20/250 x 1/4 per fire tick here).
        BlockPos wool = new BlockPos(O + 40, Y, RZ);
        world.setBlock(wool, Blocks.HAY_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        world.setBlock(wool.east(2), STONE, Block.UPDATE_CLIENTS);
        LatticeLevel fireLevel = w.levelOrCreate(-1, wool.getX() << 1, wool.getZ() << 1);
        BlockPos above = fireLevel.levelPos(wool.getX() << 1, (Y << 1) + 2, wool.getZ() << 1);
        BlockPos besideStone = fireLevel.levelPos((wool.getX() + 2) << 1, (Y << 1) + 2, wool.getZ() << 1);
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(5);
        int ticks = 0;
        while (ticks < 400 && world.getBlockState(wool).is(Blocks.HAY_BLOCK)) {
            gulliverblocks.matter.Escalation.fireTick(fireLevel, above, random);
            gulliverblocks.matter.Escalation.fireTick(fireLevel, besideStone, random);
            ticks++;
        }
        check(world.getBlockState(wool).is(Blocks.FIRE) && world.getBlockState(wool.east(2)).is(Blocks.STONE),
                "P5: a 1/2 fire sets a normal hay block on fire in the world after " + ticks + " fire ticks; a normal stone never burns");
        world.setBlock(wool, AIR, Block.UPDATE_CLIENTS);

        // A normal fire next to a split cell with a 1/8 hay floor: mean burn odds 20 x 64/512; the hay on the facing side burns.
        BlockPos fire = new BlockPos(O + 44, Y, RZ);
        boolean floor = true;
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) floor &= w.place(-3, ((O + 45) << 3) + dx, Y << 3, (RZ << 3) + dz, Blocks.HAY_BLOCK.defaultBlockState(), false) == null;
        int fireTicks = 0, west = 0, east = 0;
        while (fireTicks < 2000 && west == 0) {
            gulliverblocks.matter.Escalation.fireTick(world, fire, random);
            fireTicks++;
            west = 0;
            for (int dz = 0; dz < 8; dz++) if (w.classify(-3, (O + 45) << 3, Y << 3, (RZ << 3) + dz).state().is(Blocks.FIRE)) west++;
        }
        for (int dz = 0; dz < 8; dz++) if (w.classify(-3, ((O + 45) << 3) + 7, Y << 3, (RZ << 3) + dz).state().is(Blocks.FIRE)) east++;
        check(floor && west == 8 && east == 0, "P5: a normal fire sets the 1/8 hay on the facing side of a split cell on fire after " + fireTicks
                + " fire ticks (" + west + " of 8 there, " + east + " on the far side)");
        for (int dz = 0; dz < 8; dz++) w.remove(-3, (O + 45) << 3, Y << 3, (RZ << 3) + dz);
    }

    // ------------------------------------------------------------------ 12.5 pistons

    private static void pistonSetup(ServerLevel world, LatticeWorld w) {
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        // A 1/8 piston against a normal stone.
        world.setBlock(new BlockPos(PX + 1, Y, O), STONE, Block.UPDATE_ALL);
        boolean ok = w.place(-3, (PX << 3) + 7, Y << 3, O << 3, piston, false) == null;
        // A 1/8 piston pushing a 1/8 stone into normal air.
        ok &= w.place(-3, (QX << 3) + 6, Y << 3, O << 3, piston, false) == null;
        ok &= w.place(-3, (QX << 3) + 7, Y << 3, O << 3, STONE, false) == null;
        check(ok, "P5: place the 1/8 pistons");
        // Normal pistons and split cells: one with a 1/8 floor and a 1/4 glass, one with a 1/8 obsidian, one in a chain with a normal stone.
        BlockState worldPiston = piston;
        for (int r = 0; r < 3; r++) {
            int x = RX + 6 * r;
            world.setBlock(new BlockPos(x, Y, RZ), worldPiston, Block.UPDATE_ALL);
            if (r != 1) for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) ok &= w.place(-3, ((x + 1) << 3) + dx, Y << 3, (RZ << 3) + dz, STONE, false) == null;
        }
        ok &= w.place(-2, ((RX + 1) << 2) + 1, (Y << 2) + 1, (RZ << 2) + 1, Blocks.GLASS.defaultBlockState(), false) == null;
        ok &= w.place(-3, ((RX + 7) << 3) + 3, (Y << 3) + 3, (RZ << 3) + 3, Blocks.OBSIDIAN.defaultBlockState(), false) == null;
        world.setBlock(new BlockPos(RX + 14, Y, RZ), STONE, Block.UPDATE_ALL);
        // A sticky piston that pushes a split cell and pulls it back.
        world.setBlock(new BlockPos(SX, Y, RZ), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) ok &= w.place(-3, ((SX + 1) << 3) + dx, Y << 3, (RZ << 3) + dz, STONE, false) == null;
        // A 1/2 piston and a 1/2 split cell holding one 1/8 stone, pushed across a world cell border.
        ok &= w.place(-1, HX, Y << 1, RZ << 1, piston, false) == null;
        ok &= w.place(-3, (HX + 1) << 2, Y << 3, RZ << 3, STONE, false) == null;
        check(ok, "P5: normal pistons in front of split cells");
        // A 2x piston and a 2x stone: covers move with their big block.
        {
            boolean big = w.place(1, BX, Y >> 1, BZ, piston, false) == null;
            big &= w.place(1, BX + 1, Y >> 1, BZ, STONE, false) == null;
            check(big, "P5: place a 2x piston and a 2x stone");
        }
    }

    private static void power(LatticeWorld w) {
        boolean ok = w.place(-3, (PX << 3) + 6, Y << 3, O << 3, Blocks.REDSTONE_BLOCK.defaultBlockState(), false) == null;
        ok &= w.place(1, BX - 1, Y >> 1, BZ, Blocks.REDSTONE_BLOCK.defaultBlockState(), false) == null;
        ok &= w.place(-1, HX - 1, Y << 1, RZ << 1, Blocks.REDSTONE_BLOCK.defaultBlockState(), false) == null;
        ok &= w.place(-3, ((LX + 3) << 3) + 6, (Y << 3) + 3, (O << 3) + 3, Blocks.REDSTONE_BLOCK.defaultBlockState(), false) == null;
        w.level().setBlock(new BlockPos(SX - 1, Y, RZ), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        for (int r = 0; r < 3; r++) w.level().setBlock(new BlockPos(RX + 6 * r - 1, Y, RZ), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        ok &= w.place(-3, (QX << 3) + 5, Y << 3, O << 3, Blocks.REDSTONE_BLOCK.defaultBlockState(), false) == null;
        check(ok, "P5: power the 1/8 pistons");
    }

    private static void pistonCheck(ServerLevel world, LatticeWorld w) {
        BlockState p = stateAt(w, (PX << 3) + 7, Y << 3, O << 3);
        check(p.getBlock() == Blocks.PISTON && !p.getValue(PistonBaseBlock.EXTENDED) && world.getBlockState(new BlockPos(PX + 1, Y, O)).is(Blocks.STONE),
                "P5: a 1/8 piston can't move a normal stone (" + p + ")");
        BlockState q = stateAt(w, (QX << 3) + 6, Y << 3, O << 3);
        BlockState head = stateAt(w, (QX << 3) + 7, Y << 3, O << 3);
        BlockState pushed = stateAt(w, (QX + 1) << 3, Y << 3, O << 3);
        check(q.getBlock() == Blocks.PISTON && q.getValue(PistonBaseBlock.EXTENDED) && head.is(Blocks.PISTON_HEAD) && pushed.is(Blocks.STONE)
                        && world.getBlockState(new BlockPos(QX + 1, Y, O)).getBlock() == GBBlocks.SPLIT,
                "P5: a 1/8 piston pushes a 1/8 stone into normal air, which splits (" + q + ", " + head + ", " + pushed + ")");
        var be = fine(w).getBlockEntity(fpos(w, ((LX + 3) << 3) + 7, (Y << 3) + 3, (O << 3) + 3));
        ItemStack dispensed = be instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity d ? d.getItem(0) : ItemStack.EMPTY;
        check(dispensed.is(Items.LAVA_BUCKET) && world.getBlockState(new BlockPos(LX + 4, Y, O)).getBlock() == GBBlocks.SPLIT,
                "P5: the 1/8 dispenser fills its bucket from the normal lava source, which splits (" + dispensed + ")");
        // A normal piston moves a split cell as one rigid group.
        boolean moved = world.getBlockState(new BlockPos(RX + 1, Y, RZ)).is(Blocks.PISTON_HEAD) && world.getBlockState(new BlockPos(RX + 2, Y, RZ)).getBlock() == GBBlocks.SPLIT;
        int floor = 0;
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) if (w.classify(-3, ((RX + 2) << 3) + dx, Y << 3, (RZ << 3) + dz).state().is(Blocks.STONE)) floor++;
        Info<BlockState> glass2 = w.classify(-2, ((RX + 2) << 2) + 1, (Y << 2) + 1, (RZ << 2) + 1);
        check(moved && floor == 64 && glass2.kind() == Kind.REAL && glass2.state().is(Blocks.GLASS),
                "P5: a normal piston pushes a split cell as one group: 1/8 floor (" + floor + " of 64) and 1/4 glass arrive one block further (" + glass2 + ")");
        BlockState stuck = world.getBlockState(new BlockPos(RX + 6, Y, RZ));
        check(stuck.is(Blocks.PISTON) && !stuck.getValue(PistonBaseBlock.EXTENDED) && w.classify(-3, ((RX + 7) << 3) + 3, (Y << 3) + 3, (RZ << 3) + 3).state().is(Blocks.OBSIDIAN),
                "P5: a split cell holding a 1/8 obsidian is immovable (" + stuck + ")");
        int chainFloor = 0;
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) if (w.classify(-3, ((RX + 14) << 3) + dx, Y << 3, (RZ << 3) + dz).state().is(Blocks.STONE)) chainFloor++;
        check(world.getBlockState(new BlockPos(RX + 13, Y, RZ)).is(Blocks.PISTON_HEAD) && world.getBlockState(new BlockPos(RX + 14, Y, RZ)).getBlock() == GBBlocks.SPLIT
                        && chainFloor == 64 && world.getBlockState(new BlockPos(RX + 15, Y, RZ)).is(Blocks.STONE),
                "P5: a split cell and a normal stone in one push both move (" + chainFloor + " of 64)");
        Info<BlockState> halfHead = w.classify(-1, HX + 1, Y << 1, RZ << 1), tiny = w.classify(-3, (HX + 2) << 2, Y << 3, RZ << 3);
        check(halfHead.state().is(Blocks.PISTON_HEAD) && tiny.kind() == Kind.REAL && tiny.state().is(Blocks.STONE)
                        && world.getBlockState(new BlockPos((HX + 2) >> 1, Y, RZ)).getBlock() == GBBlocks.SPLIT,
                "P5: a 1/2 piston pushes a 1/2 split cell; its 1/8 stone moves into the next world cell, which splits (" + halfHead + ", " + tiny + ")");
        SelfTest.noViolations(w, new Box(RX - 2, Y - 1, RZ - 1, RX + 32, Y + 2, RZ + 2), "P5: the split pushes leave a valid tree");
        Info<BlockState> bigHead = w.classify(1, BX + 1, Y >> 1, BZ), bigStone = w.classify(1, BX + 2, Y >> 1, BZ);
        check(bigHead.state().is(Blocks.PISTON_HEAD) && bigStone.state().is(Blocks.STONE)
                        && world.getBlockState(new BlockPos((BX + 2) << 1, Y, BZ << 1)).getBlock() == GBBlocks.COVER
                        && world.getBlockState(new BlockPos(((BX + 1) << 1) + 1, Y + 1, (BZ << 1) + 1)).getBlock() == GBBlocks.COVER,
                "P5: a 2x piston pushes a 2x stone; the world covers move with it (" + bigHead + ", " + bigStone + ")");
        SelfTest.noViolations(w, new Box(PX - 1, Y - 1, O - 1, QX + 3, Y + 2, O + 2), "P5: the pistons leave a valid tree");
        SelfTest.noViolations(w, new Box((BX - 1) << 1, Y, BZ << 1, (BX + 3) << 1, Y + 2, (BZ + 1) << 1), "P5: the 2x push leaves a valid tree");
    }
}
