package gulliverblocks.debug;

import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * Round 12, water across scales (part index 33, docs/status/R12-water.md). The owner's play-test 8: "a 1/8 channel
 * built against a normal pond: the water doesn't join, a gap stays". DESIGN.md 6.5: a coarse fluid cell seen from a
 * finer lattice is fine fluid (sources below the coarse surface), and fine fluid logic does the rest; fine fluid
 * reaching coarse fluid of the same type ends there.
 *
 * Stations (each a 3 x 3 normal pond on a stone floor, closed by a ring and a roof so nothing flows or freezes in the
 * world): a 1/8 channel built beside the pond (A) and the pond filled beside an existing channel (B); a 1/2 channel
 * (C); lava beside a 1/8 channel flows in but makes no 1/8 lava source and costs the normal lava nothing (D); the
 * owner's case, a 1/8 channel dug through the pond's bank with a 1/8 bucket of water at its far end (E); a channel
 * built as an older version left it, no fluid tick pending, fills after the restart (F); one built just before the
 * save, its ticks pending, fills after the restart (G); 1/8 water poured above a pond falls onto it and ends at its
 * surface, no 1/8 sheet over it (H); a 2x water source fills a 1/8 channel beside it and stays one 2x source (I).
 */
public final class SelfTestR12Water implements SelfTestPart {
    private static final int O = SelfTestPart.origin(33), OY = 104;
    private static final Box AREA = new Box(O - 4, OY - 2, O - 4, O + 16, OY + 5, O + 62);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState(),
            DIRT = Blocks.DIRT.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), LAVA = Blocks.LAVA.defaultBlockState();
    /** Rows (world z of each station's middle line). */
    private static final int ZA = O + 2, ZB = O + 8, ZC = O + 14, ZD = O + 20, ZE = O + 26, ZF = O + 32, ZG = O + 38, ZH = O + 44;
    /** I: a 2x water source (world x O+2..O+3, y OY..OY+1, z ZI-1..ZI) with the 1/8 channel east of its lower half. */
    private static final int ZI = O + 51;
    /** The pond is world x O+1 .. O+3 around the row; the channel starts at world x O+4. */
    private static final int PX = O + 1, CX = O + 4;
    /** The area is forced and built after the busy first ticks of the other parts (their chunks and timed stations come first). */
    private static final int PREPARE = 30, PONDS = 34, CHANNELS = 36, OWNER_BUCKET = 38, LATE_POND = 44, FALL = 46;
    /** J: a 1/8 body's uses on the settled pond of H (its corner cells, away from H's falls). */
    private static final int USES = 160;
    private final java.util.List<net.minecraft.world.entity.Entity> made = new java.util.ArrayList<>();
    private static final int CHECK = 150, LAVA_CHECK = 330, PENDING_BUILD = 476, CLEAR_BUILD = 477, END = 479;
    private static final int VERIFY_CHECK = 80;

    @Override
    public String name() {
        return "R12 water";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R12 water: " + what);
    }

    // ------------------------------------------------------------------ cells

    /** The cell of lattice k at sub-cell (dx, dy, dz) of a world cell. */
    private static Cell sub(int k, int wx, int wy, int wz, int dx, int dy, int dz) {
        return new Cell(k, (wx << -k) + dx, (wy << -k) + dy, (wz << -k) + dz);
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    private static FluidState fluid(LatticeWorld w, Cell c) {
        return state(w, c).getFluidState();
    }

    // ------------------------------------------------------------------ building

    /** A 3 x 3 pond of {@code fluid} (null: air) west of the channel cell, its ring and roof (stone, or the bank's dirt). */
    private static void pond(ServerLevel world, int z, BlockState fluid, BlockState bank, int channelCells, int roofY) {
        for (int x = PX - 1; x <= CX + channelCells; x++)
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos p = new BlockPos(x, OY, z + dz);
                boolean pond = x >= PX && x < CX && Math.abs(dz) <= 1;
                boolean channel = x >= CX && x < CX + channelCells && dz == 0;
                if (!pond && !channel) world.setBlock(p, bank, Block.UPDATE_ALL);
                for (int y = OY + 1; y < roofY; y++) world.setBlock(new BlockPos(x, y, z + dz), AIR, Block.UPDATE_ALL);
                world.setBlock(new BlockPos(x, roofY, z + dz), STONE, Block.UPDATE_ALL);
            }
    }

    private static void fill(ServerLevel world, int z, BlockState fluid) {
        for (int x = PX; x < CX; x++)
            for (int dz = -1; dz <= 1; dz++) world.setBlock(new BlockPos(x, OY, z + dz), fluid, Block.UPDATE_ALL);
    }

    /** R9's 1/8 channel in one world cell: a stone floor, walls on both long sides and at the far end (three high), open towards -x. */
    private static boolean channel8(LatticeWorld w, int z) {
        boolean ok = true;
        for (int x = 0; x < 8; x++)
            for (int dz = 0; dz < 8; dz++) {
                Cell f = sub(-3, CX, OY, z, x, 0, dz);
                ok &= w.place(-3, f.x(), f.y(), f.z(), STONE, true) == null;
                boolean wall = dz == 0 || dz == 7 || x == 7;
                for (int y = 1; y <= 3 && wall; y++) {
                    Cell c = sub(-3, CX, OY, z, x, y, dz);
                    ok &= w.place(-3, c.x(), c.y(), c.z(), STONE, true) == null;
                }
            }
        return ok;
    }

    /** A 1/2 channel through two world cells: a 1/2 stone floor (the lower half), open above it and towards -x. */
    private static boolean channel2(LatticeWorld w, int z) {
        boolean ok = true;
        for (int cx = CX; cx < CX + 2; cx++)
            for (int x = 0; x < 2; x++)
                for (int dz = 0; dz < 2; dz++) {
                    Cell f = sub(-1, cx, OY, z, x, 0, dz);
                    ok &= w.place(-1, f.x(), f.y(), f.z(), STONE, true) == null;
                }
        return ok;
    }

    /** The owner's case: the two bank blocks east of the pond become 1/8 dirt with a channel two wide and seven deep dug through them. */
    private static boolean dugBank(LatticeWorld w, int z) {
        boolean ok = true;
        for (int cx = CX; cx < CX + 2; cx++)
            for (int x = 0; x < 8; x++)
                for (int y = 0; y < 8; y++)
                    for (int dz = 0; dz < 8; dz++) {
                        boolean dug = y >= 1 && (dz == 3 || dz == 4);
                        if (dug) continue;
                        Cell c = sub(-3, cx, OY, z, x, y, dz);
                        ok &= w.place(-3, c.x(), c.y(), c.z(), DIRT, true) == null;
                    }
        return ok;
    }

    // ------------------------------------------------------------------ judging

    /** Cells of the 1/8 channel's floor layer (y 1, x 0..6, z 1..6) holding {@code type}. */
    private static int wet8(LatticeWorld w, int z, net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> type) {
        int n = 0;
        for (int x = 0; x <= 6; x++)
            for (int dz = 1; dz <= 6; dz++) if (fluid(w, sub(-3, CX, OY, z, x, 1, dz)).is(type)) n++;
        return n;
    }

    private static int wetMouth8(LatticeWorld w, int z) {
        int n = 0;
        for (int dz = 1; dz <= 6; dz++) if (fluid(w, sub(-3, CX, OY, z, 0, 1, dz)).is(FluidTags.WATER)) n++;
        return n;
    }

    private static int sources8(LatticeWorld w, int z, net.minecraft.world.level.material.Fluid type) {
        int n = 0;
        for (int x = 0; x <= 6; x++)
            for (int y = 1; y <= 7; y++)
                for (int dz = 1; dz <= 6; dz++) {
                    FluidState f = fluid(w, sub(-3, CX, OY, z, x, y, dz));
                    if (f.isSource() && f.getType().isSame(type)) n++;
                }
        return n;
    }

    private static int pondSources(ServerLevel world, int z, net.minecraft.world.level.material.Fluid type) {
        int n = 0;
        for (int x = PX; x < CX; x++)
            for (int dz = -1; dz <= 1; dz++) {
                BlockState s = world.getBlockState(new BlockPos(x, OY, z + dz));
                if (s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock && s.getFluidState().isSource()
                        && s.getFluidState().getType().isSame(type)) n++;
            }
        return n;
    }

    private static String row8(LatticeWorld w, int z) {
        StringBuilder s = new StringBuilder();
        for (int dz = 1; dz <= 6; dz++) {
            s.append(dz == 1 ? "" : "|");
            for (int x = 0; x <= 6; x++) {
                FluidState f = fluid(w, sub(-3, CX, OY, z, x, 1, dz));
                s.append(f.isEmpty() ? "." : f.isSource() ? "S" : Integer.toString(f.getAmount()));
            }
        }
        return s.toString();
    }

    private void judgeChannel8(LatticeWorld w, int z, String what) {
        int wet = wet8(w, z, FluidTags.WATER), mouth = wetMouth8(w, z);
        check(wet == 42 && mouth == 6, what + ": the 1/8 channel fills from the coarser water beside it (" + wet + " of 42 cells wet, "
                + mouth + " of 6 at the mouth; " + row8(w, z) + ")");
    }

    // ------------------------------------------------------------------ phases

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == PREPARE) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == PONDS) {
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int x = AREA.minX(); x < AREA.maxX(); x++)
                    for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                        for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y < OY ? STONE : AIR, Block.UPDATE_CLIENTS);
                BlockPos at = new BlockPos(CX, OY, ZA);
                var biome = world.getBiome(at).value();
                gulliverblocks.GulliverBlocks.LOGGER.info("selftest R12 water: biome at the stations {} (cold enough to snow: {})",
                        world.getBiome(at).getRegisteredName(), biome.coldEnoughToSnow(at, world.getSeaLevel()));
                pond(world, ZA, WATER, STONE, 1, OY + 1);
                fill(world, ZA, WATER);
                pond(world, ZB, WATER, STONE, 1, OY + 1);
                pond(world, ZC, WATER, STONE, 2, OY + 1);
                fill(world, ZC, WATER);
                pond(world, ZD, LAVA, STONE, 1, OY + 1);
                fill(world, ZD, LAVA);
                pond(world, ZE, WATER, DIRT, 2, OY + 1);
                fill(world, ZE, WATER);
                pond(world, ZH, WATER, STONE, 0, OY + 2);
                world.setBlock(new BlockPos(CX, OY, ZH), STONE, Block.UPDATE_ALL);
                fill(world, ZH, WATER);
                for (int x = O + 1; x <= CX + 1; x++)
                    for (int z = ZI - 2; z <= ZI + 1; z++) {
                        boolean big = x >= O + 2 && x <= O + 3 && z >= ZI - 1 && z <= ZI;
                        for (int y = OY; y <= OY + 1; y++) if (!big && !(x == CX && y == OY && z == ZI)) world.setBlock(new BlockPos(x, y, z), STONE, Block.UPDATE_ALL);
                        world.setBlock(new BlockPos(x, OY + 2, z), STONE, Block.UPDATE_ALL);
                    }
                check(w.place(1, (O + 2) >> 1, OY >> 1, (ZI - 1) >> 1, WATER, false) == null, "I: place a 2x water source");
            } else if (tick == CHANNELS) {
                check(channel8(w, ZA), "A: build a 1/8 channel beside a normal pond");
                check(channel8(w, ZB), "B: build a 1/8 channel beside an empty pond");
                check(channel2(w, ZC), "C: build a 1/2 channel beside a normal pond");
                check(channel8(w, ZD), "D: build a 1/8 channel beside a normal lava pond");
                check(dugBank(w, ZE), "E: dig a 1/8 channel through the normal pond's bank");
                check(channel8(w, ZI), "I: build a 1/8 channel beside a 2x water source");
                // F's 1/8 chunks exist (and tick) long before F is built: its channel then gets no fresh chunk's wake (D424)
                boolean pre = true;
                for (int x : new int[]{PX, PX + 2, CX})
                    for (int z : new int[]{ZF - 1, ZF + 1}) {
                        Cell c = sub(-3, x, OY + 3, z, 0, 0, 0);
                        pre &= w.place(-3, c.x(), c.y(), c.z(), STONE, true) == null;
                    }
                check(pre, "F: its 1/8 chunks are made early (a 1/8 stone in each, high above the station)");
            } else if (tick == OWNER_BUCKET) {
                Cell src = sub(-3, CX + 1, OY, ZE, 6, 1, 3);
                check(w.place(-3, src.x(), src.y(), src.z(), WATER, false) == null, "E: a 1/8 water source at the channel's far end (the owner's bucket)");
            } else if (tick == LATE_POND) {
                fill(world, ZB, WATER);
            } else if (tick == FALL) {
                Cell src = sub(-3, PX + 1, OY + 1, ZH, 3, 4, 3);
                check(w.place(-3, src.x(), src.y(), src.z(), WATER, false) == null, "H: a 1/8 water source in the air above the middle of a normal pond");
            } else if (tick == CHECK) {
                judgeChannel8(w, ZA, "A (pond first)");
                judgeChannel8(w, ZB, "B (channel first, the pond filled beside it)");
                judgeChannel2(w);
                judgeOwner(world, w);
                judgeFall(world, w);
                judgeChannel8(w, ZI, "I (a 2x water source)");
                LatticeLevel big = w.lattice(1);
                BlockState b = big == null ? AIR : big.rawState(big.levelPos((O + 2) >> 1, OY >> 1, (ZI - 1) >> 1));
                check(b.getFluidState().isSource() && b.getFluidState().is(FluidTags.WATER), "I: the 2x water source stays one 2x source (" + b + ")");
            } else if (tick == USES) {
                uses(server, world, w);
            } else if (tick == LAVA_CHECK) {
                judgeLava(world, w, false);
                for (net.minecraft.world.entity.Entity e : made) e.discard();
                made.clear();
            } else if (tick == CLEAR_BUILD) {
                pond(world, ZF, WATER, STONE, 1, OY + 1);
                fill(world, ZF, WATER);
                channel8(w, ZF);
                SelfTest.settle(w);
                // as an older version saved it: no fluid tick pending anywhere at the pond or in the channel, at any fine lattice
                // (the pond's 1/2 and 1/4 slices flow into the parts of the channel those lattices own)
                for (int k = -1; k >= -3; k--) {
                    int n = (1 << -k) - 1;
                    Cell lo = sub(k, PX, OY, ZF - 1, 0, 0, 0), hi = sub(k, CX, OY, ZF + 1, n, n, n);
                    LatticeLevel l = w.tileAt(k, lo.x(), lo.y(), lo.z());
                    if (l != null) l.getFluidTicks().clearArea(BoundingBox.fromCorners(l.levelPos(lo.x(), lo.y(), lo.z()), l.levelPos(hi.x(), hi.y(), hi.z())));
                }
            } else if (tick == PENDING_BUILD) {
                pond(world, ZG, WATER, STONE, 1, OY + 1);
                fill(world, ZG, WATER);
                channel8(w, ZG);
            } else if (tick == END) {
                // F is saved as an older version left it: dry, and no fluid tick pending at the pond's 1/8 cells beside the mouth
                int wet = wet8(w, ZF, FluidTags.WATER), pending = 0;
                Cell m = sub(-3, CX - 1, OY, ZF, 7, 0, 0);
                LatticeLevel l = w.tileAt(-3, m.x(), m.y(), m.z());
                for (int y = 1; y <= 7 && l != null; y++)
                    for (int dz = 1; dz <= 6; dz++)
                        if (l.getFluidTicks().hasScheduledTick(l.levelPos(m.x(), m.y() + y, m.z() + dz), Fluids.WATER)) pending++;
                check(wet == 0 && pending == 0, "F: a channel left as an older version saved it is dry before the restart, no fluid tick pending ("
                        + wet + " cells wet, " + pending + " of the pond's 1/8 cells beside the mouth with a tick; " + row8(w, ZF) + ")");
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R12 water self-test step {} failed", tick, e);
            check(false, "step at tick " + tick + " threw " + e);
        }
    }

    private static void judgeChannel2(LatticeWorld w) {
        int wet = 0;
        StringBuilder s = new StringBuilder();
        for (int cx = CX; cx < CX + 2; cx++)
            for (int x = 0; x < 2; x++)
                for (int dz = 0; dz < 2; dz++) {
                    FluidState f = fluid(w, sub(-1, cx, OY, ZC, x, 1, dz));
                    if (f.is(FluidTags.WATER)) wet++;
                    s.append(f.isEmpty() ? "." : f.isSource() ? "S" : Integer.toString(f.getAmount()));
                }
        check(wet == 8, "C: the 1/2 channel fills from the normal pond (" + wet + " of 8 cells wet; " + s + ")");
    }

    /** E: every cell of the dug channel's floor layer is wet, from the pond's side to the far end, and the pond is untouched. */
    private static void judgeOwner(ServerLevel world, LatticeWorld w) {
        int wet = 0, firstDry = -1;
        StringBuilder s = new StringBuilder();
        for (int x = 0; x < 16; x++) {
            int cx = CX + (x >> 3);
            for (int dz = 3; dz <= 4; dz++) {
                FluidState f = fluid(w, sub(-3, cx, OY, ZE, x & 7, 1, dz));
                if (f.is(FluidTags.WATER)) wet++;
                else if (firstDry < 0) firstDry = x;
            }
            FluidState f = fluid(w, sub(-3, cx, OY, ZE, x & 7, 1, 3));
            s.append(f.isEmpty() ? "." : f.isSource() ? "S" : Integer.toString(f.getAmount()));
        }
        check(wet == 32, "E (owner's case): the 1/8 channel dug into the pond's bank fills, its water touching the pond's with no dry cell between ("
                + wet + " of 32 wet, first dry at " + firstDry + "; " + s + ")");
        check(pondSources(world, ZE, Fluids.WATER) == 9, "E: the normal pond stays nine normal water sources (" + pondSources(world, ZE, Fluids.WATER) + ")");
    }

    /**
     * H: 1/8 water poured above a normal pond falls onto it and ends at its surface. A source in the air spreads one
     * cell to each side before it falls (vanilla's plus), so five 1/8 columns come down; every 1/8 water cell just
     * above the pond is part of a fall, none lies on the pond as a flowing sheet, and the pond stays nine normal sources.
     */
    private static void judgeFall(ServerLevel world, LatticeWorld w) {
        int falls = 0, sheet = 0;
        StringBuilder s = new StringBuilder();
        for (int x = 0; x < 8; x++)
            for (int dz = 0; dz < 8; dz++) {
                FluidState f = fluid(w, sub(-3, PX + 1, OY + 1, ZH, x, 0, dz));
                if (f.isEmpty()) continue;
                boolean falling = !f.isSource() && f.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING);
                if (falling) falls++;
                else sheet++;
                s.append(" (").append(x).append(",").append(dz).append(")").append(falling ? "f" : f.isSource() ? "S" : Integer.toString(f.getAmount()));
            }
        int pond = pondSources(world, ZH, Fluids.WATER);
        check(falls == 5 && sheet == 0 && pond == 9, "H: 1/8 water poured above a normal pond falls onto it and ends at its surface (" + falls
                + " falling 1/8 cells just above it, " + sheet + " lying on it;" + s + "; " + pond + " of 9 pond sources)");
    }

    // ------------------------------------------------------------------ J: uses at 1/8 on normal water

    private static net.minecraft.server.level.ServerPlayer tiny(MinecraftServer server, ServerLevel world, String name) {
        net.minecraft.server.level.ServerPlayer p = new net.minecraft.server.level.ServerPlayer(server, world,
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("gulliver_blocks_r12w_" + name).getBytes()), "gb_r12w_" + name),
                net.minecraft.server.level.ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }
        };
        gulliverblocks.api.Bodies.setTestSize(p, 0.125D);
        p.refreshDimensions();
        return p;
    }

    /** A tiny's use of a 1/8 item, its eye {@code above} world blocks over the middle of pond cell (x, z), looking straight down. */
    private static net.minecraft.world.InteractionResult use(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.item.Item item, int x, int z,
                                                              double above) {
        net.minecraft.world.item.ItemStack stack = gulliverblocks.api.ItemScale.with(new net.minecraft.world.item.ItemStack(item), -3);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        double eye = OY + 8.0D / 9.0D + above;
        p.setPos(x + 0.5D, eye - p.getEyeHeight(), z + 0.5D);
        p.setYRot(0.0F);
        p.setXRot(90.0F);
        return gulliverblocks.matter.ItemUse.use(p, stack, net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    /**
     * J: what a 1/8 body does on a normal pond whose slices have settled (D422's film on top): a 1/8 spawn egg makes a
     * 1/8 pig, a 1/8 bucket fills, a 1/8 boat is put on the water, a 1/8 lily pad lies on it (above the film, D425).
     */
    private void uses(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        net.minecraft.server.level.ServerPlayer p = tiny(server, world, "user");
        for (double above : new double[]{0.46D, 0.25D}) {
            int x = above > 0.3D ? PX : PX + 2;
            net.minecraft.world.InteractionResult r = use(p, net.minecraft.world.item.Items.PIG_SPAWN_EGG, x, ZH - 1, above);
            net.minecraft.world.phys.Vec3 c = new net.minecraft.world.phys.Vec3(x + 0.5D, OY + 0.5D, ZH - 0.5D);
            java.util.List<net.minecraft.world.entity.animal.pig.Pig> pigs = world.getEntitiesOfClass(net.minecraft.world.entity.animal.pig.Pig.class,
                    new net.minecraft.world.phys.AABB(c, c).inflate(0.8D));
            made.addAll(pigs);
            check(r != null && r.consumesAction() && pigs.size() == 1 && gulliverblocks.matter.EntityItems.home(pigs.get(0)) == -3,
                    "J: a 1/8 body's 1/8 spawn egg on a settled normal pond makes a 1/8 pig (eye " + above + " above the surface; " + r + ", " + pigs + ")");
        }
        net.minecraft.world.InteractionResult r = use(p, net.minecraft.world.item.Items.BUCKET, PX + 2, ZH + 1, 0.25D);
        net.minecraft.world.item.ItemStack held = p.getMainHandItem();
        check(held.is(net.minecraft.world.item.Items.WATER_BUCKET) && gulliverblocks.api.ItemScale.of(held) == -3,
                "J: a 1/8 bucket fills from a settled normal pond (" + r + ", " + held + ")");
        // from above the boat's (and the pad's) own height: vanilla refuses either where the user's body is
        r = use(p, net.minecraft.world.item.Items.OAK_BOAT, PX, ZH + 1, 0.46D);
        net.minecraft.world.phys.Vec3 bc = new net.minecraft.world.phys.Vec3(PX + 0.5D, OY + 0.9D, ZH + 1.5D);
        java.util.List<net.minecraft.world.entity.vehicle.boat.AbstractBoat> boats = world.getEntitiesOfClass(net.minecraft.world.entity.vehicle.boat.AbstractBoat.class,
                new net.minecraft.world.phys.AABB(bc, bc).inflate(0.6D));
        made.addAll(boats);
        check(r != null && r.consumesAction() && boats.size() == 1 && gulliverblocks.matter.EntityItems.home(boats.get(0)) == -3,
                "J: a 1/8 boat is put on a settled normal pond (" + r + ", " + boats + ")");
        r = use(p, net.minecraft.world.item.Items.LILY_PAD, PX + 1, ZH + 1, 0.46D);
        int pads = 0;
        String where = "";
        for (int y = 6; y <= 9; y++)
            for (int dx = 0; dx < 8; dx++)
                for (int dz = 0; dz < 8; dz++) {
                    Cell c = y < 8 ? sub(-3, PX + 1, OY, ZH + 1, dx, y, dz) : sub(-3, PX + 1, OY + 1, ZH + 1, dx, y - 8, dz);
                    if (state(w, c).is(Blocks.LILY_PAD)) {
                        pads++;
                        where = " at 1/8 y " + y;
                    }
                }
        check(r != null && r.consumesAction() && pads == 1, "J: a 1/8 lily pad lies on a settled normal pond (" + r + ", " + pads + " pads" + where + ")");
        gulliverblocks.api.Bodies.setTestSize(p, null);
    }

    private static void judgeLava(ServerLevel world, LatticeWorld w, boolean restarted) {
        String when = restarted ? " (after the restart)" : "";
        int lava = wet8(w, ZD, FluidTags.LAVA), sources = sources8(w, ZD, Fluids.LAVA), pond = pondSources(world, ZD, Fluids.LAVA);
        check(lava >= 6 && sources == 0 && pond == 9, "D: normal lava flows into the 1/8 channel beside it but makes no 1/8 lava source and keeps its own"
                + when + " (" + lava + " cells with lava, " + sources + " 1/8 lava sources, " + pond + " of 9 normal sources; " + row8(w, ZD) + ")");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == 1) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == VERIFY_CHECK) {
                judgeChannel8(w, ZF, "F (after the restart, no tick was pending)");
                judgeChannel8(w, ZG, "G (after the restart, ticks were pending)");
                judgeChannel8(w, ZA, "A (after the restart)");
                judgeLava(world, w, true);
            } else if (tick == VERIFY_CHECK + 10) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R12 water self-test verify step {} failed", tick, e);
            check(false, "verify step at tick " + tick + " threw " + e);
        }
    }
}
