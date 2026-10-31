package gulliverblocks.debug;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBTickets;
import gulliverblocks.lattice.LatticeGeometry;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeLevels;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.TicketMirror;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Development self-test, enabled with -Dgulliver_blocks.selftest=true. It
 * runs on the server at the end of server ticks, logs one PASS/FAIL line
 * and stops a dedicated server. Two phases, selected with
 * -Dgulliver_blocks.selftest.phase:
 * <ul>
 * <li>{@code place} (default): lattice levels, geometry, scenarios, the
 *     write guard, a random-operation property test on the real levels, a
 *     1/8 water flow, and fixtures at every lattice for the next phase.</li>
 * <li>{@code verify}: after a restart, the fixtures are still there, the
 *     lattice chunks are ticketed from the world and random-tick.</li>
 * </ul>
 */
public final class SelfTest {
    public static final boolean ENABLED = Boolean.getBoolean("gulliver_blocks.selftest");
    private static final String PHASE = System.getProperty("gulliver_blocks.selftest.phase", "place");

    /** Everything happens around here, far from spawn. */
    private static final int OX = 4096, OY = 104, OZ = 4096;
    private static final Box PROPERTY = new Box(OX, OY, OZ, OX + 8, OY + 8, OZ + 8);
    private static final Box AREA = new Box(OX - 8, OY - 8, OZ - 8, OX + 136, OY + 24, OZ + 136);
    /** Fixtures: one block per lattice, placed by command, checked after the restart. */
    private static final int FX = OX + 64, FY = OY, FZ = OZ + 64;
    private static final DyeColor[] COLORS = {DyeColor.RED, DyeColor.ORANGE, DyeColor.YELLOW, DyeColor.LIME,
            DyeColor.LIGHT_BLUE, DyeColor.BLUE, DyeColor.PURPLE};
    /** The 1/8 basin: a world cell with a 1/8 stone floor and walls; later a wall cell on +x is opened. */
    private static final int WX = OX + 14, WY = OY - 3, WZ = OZ + 14;

    private static final List<String> failures = new ArrayList<>();
    private static int startTick = -1;
    private static boolean done;

    private SelfTest() {}

    public static void onTickEnd(MinecraftServer server) {
        if (!ENABLED || done) return;
        if (startTick < 0) {
            if (server.getTickCount() < 40) return;
            startTick = server.getTickCount();
        }
        int t = server.getTickCount() - startTick;
        ServerLevel world = server.overworld();
        try {
            if (PHASE.equals("verify")) verifyPhase(server, world, t);
            else placePhase(server, world, t);
        } catch (Throwable e) {
            GulliverBlocks.LOGGER.error("Gulliver Blocks self-test crashed", e);
            failures.add("crash: " + e);
            finish(server);
        }
    }

    private static void finish(MinecraftServer server) {
        done = true;
        if (failures.isEmpty()) GulliverBlocks.LOGGER.info("GULLIVER BLOCKS SELFTEST SERVER PASS ({})", PHASE);
        else GulliverBlocks.LOGGER.error("GULLIVER BLOCKS SELFTEST SERVER FAIL ({}) {}", PHASE, failures);
        if (server.isDedicatedServer()) server.halt(false);
    }

    private static void check(boolean ok, String what) {
        if (!ok) failures.add(what);
        GulliverBlocks.LOGGER.info("selftest {} {}", ok ? "ok  " : "FAIL", what);
    }

    private static void noViolations(LatticeWorld w, Box box, String what) {
        settle(w);
        List<String> v = w.verify(box);
        check(v.isEmpty(), what + (v.isEmpty() ? "" : ": " + v.size() + " violations, first " + v.subList(0, Math.min(4, v.size()))));
    }

    private static void settle(LatticeWorld w) {
        for (int i = 0; i < 8; i++) w.settle();
    }

    private static void command(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    private static void forceArea(ServerLevel world, int x0, int z0, int x1, int z1, boolean forced) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) world.setChunkForced(cx, cz, forced);
    }

    private static int cell(int k, int world) {
        return k < 0 ? world << -k : world >> k;
    }

    // ------------------------------------------------------------------ phase 1

    private static void placePhase(MinecraftServer server, ServerLevel world, int t) {
        LatticeWorld w = LatticeWorld.of(world);
        if (t == 0) {
            registration(server, world, w);
            prepareArea(world);
            scenarios(server, world, w);
            guard(world, w);
            propertyTest(w);
            basin(w);
            fixtures(server, w);
        } else if (t == 2) {
            // The overwrite of a split (scenario 5) is repaired at the end of the tick after it.
            check(w.lattice(-1).getBlockState(levelPos(w, -1, (OX + 26) << 1, OY << 1, OZ << 1)).isAir()
                    && w.lattice(-2).index().size() > 0, "a split overwritten by /setblock takes its subtree with it");
            check(w.classify(-2, (OX + 26) << 2, OY << 2, OZ << 2).kind() == Kind.COVERED, "the overwritten cell is plain dirt again");
        } else if (t == 120) {
            LatticeLevel fine = w.lattice(-3);
            int cx = cell(-3, WX) >> 4, cz = cell(-3, WZ) >> 4;
            check(TicketMirror.appliedRadius(fine, cx, cz) == 2, "the 1/8 chunk under a ticking world chunk ticks too (radius "
                    + TicketMirror.appliedRadius(fine, cx, cz) + ")");
            basinFlowed(w);
        } else if (t == 200) {
            basinLeaked(w);
        } else if (t == 480) {
            basinDried(w);
            noViolations(w, AREA, "ownership valid over the whole test area after 400 ticks of vanilla ticking");
            forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
            finish(server);
        }
    }

    private static BlockPos levelPos(LatticeWorld w, int k, int x, int y, int z) {
        return new BlockPos(x, w.lattice(k).geometry().toLevelY(y), z);
    }

    private static void registration(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        MixinEnvironment.getCurrentEnvironment().audit();
        check(true, "mixin audit");
        check(BuiltInRegistries.BLOCK.getKey(GBBlocks.SPLIT).equals(GulliverBlocks.id("split")), "split marker registered");
        check(BuiltInRegistries.BLOCK.getKey(GBBlocks.COVER).equals(GulliverBlocks.id("cover")), "cover marker registered");
        check(GulliverBlocks.id("lattice").equals(BuiltInRegistries.TICKET_TYPE.getKey(GBTickets.LATTICE)), "lattice ticket type registered");

        // Geometry: pure scale where it fits, shifted where the 1/8 Overworld would leave the level limits.
        LatticeGeometry g3 = w.geometry(-3), g1 = w.geometry(-1), c1 = w.geometry(1), c3 = w.geometry(3);
        check(g3 != null && g3.minY() == -1536 && g3.height() == 3072 && g3.yOffset() == 1024, "1/8 Overworld geometry " + g3);
        check(g1 != null && g1.minY() == -128 && g1.height() == 768 && g1.yOffset() == 0, "1/2 Overworld geometry " + g1);
        check(c1 != null && c1.minY() == -32 && c1.height() == 192 && c1.yOffset() == 0, "2x Overworld geometry " + c1);
        check(c3 != null && c3.minY() == -16 && c3.height() == 64, "8x Overworld geometry " + c3);
        LatticeGeometry n3 = LatticeWorld.of(server.getLevel(Level.NETHER)).geometry(-3);
        check(n3 != null && n3.yOffset() == 1024 && n3.height() == 2048, "1/8 Nether geometry " + n3);

        for (int k = -3; k <= 3; k++) if (k != 0) w.latticeOrCreate(k);
        boolean all = true, ordered = true, hidden = true;
        List<String> order = new ArrayList<>();
        for (ServerLevel l : server.getAllLevels()) order.add(l.dimension().identifier().toString());
        int overworldAt = order.indexOf(world.dimension().identifier().toString());
        for (int k = -3; k <= 3; k++) {
            if (k == 0) continue;
            ServerLevel l = server.getLevel(LatticeLevels.key(world.dimension(), k));
            all &= l instanceof LatticeLevel ll && ll.lattice() == k && ll.parent() == world;
            int at = order.indexOf(LatticeLevels.key(world.dimension(), k).identifier().toString());
            ordered &= at > overworldAt && at <= overworldAt + 6;
            hidden &= !server.levelKeys().contains(LatticeLevels.key(world.dimension(), k));
        }
        check(all, "lattice levels -3..3 of the Overworld exist and are server levels");
        check(ordered, "lattice levels tick right after their world " + order);
        check(hidden, "lattice levels are not offered as dimensions");
        String refused = null;
        try {
            server.getCommands().getDispatcher().execute("execute in gulliver_blocks:lattice/minecraft/overworld/-3 run setblock 0 0 0 minecraft:stone",
                    server.createCommandSourceStack().withSuppressedOutput());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            refused = e.getMessage();
        }
        check(refused != null && w.lattice(-3).index().size() == 0, "/execute in refuses lattice levels with a command error (" + refused + ")");
    }

    private static void prepareArea(ServerLevel world) {
        forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = AREA.minX(); x < AREA.maxX(); x++)
            for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                for (int y = AREA.minY(); y < AREA.maxY(); y++)
                    world.setBlock(p.set(x, y, z), y == WY - 2 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void scenarios(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        BlockState torch = Blocks.TORCH.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();

        // 1. A 1/8 torch in a normal air cell splits the chain; removing it coalesces everything away.
        int x = OX + 16;
        check(w.place(-3, (x << 3) + 3, (OY << 3) + 1, (OZ << 3) + 4, torch, false) == null, "place a 1/8 torch in air");
        check(world.getBlockState(new BlockPos(x, OY, OZ)).getBlock() == GBBlocks.SPLIT, "its world cell is split");
        check(w.classify(-3, (x << 3) + 3, (OY << 3) + 1, (OZ << 3) + 4).state().getBlock() == Blocks.TORCH, "the 1/8 lattice holds the torch");
        check(w.remove(-3, (x << 3) + 3, (OY << 3) + 1, (OZ << 3) + 4) == null, "remove the 1/8 torch");
        check(world.getBlockState(new BlockPos(x, OY, OZ)).isAir(), "the world cell is plain air again");
        noViolations(w, new Box(x, OY, OZ, x + 1, OY + 1, OZ + 1), "scenario 1 leaves a valid tree");

        // 2. A 1/8 stone inside a normal stone changes nothing.
        x = OX + 18;
        world.setBlock(new BlockPos(x, OY, OZ), stone, Block.UPDATE_ALL);
        check(w.place(-3, x << 3, OY << 3, OZ << 3, stone, true) == null
                && world.getBlockState(new BlockPos(x, OY, OZ)) == stone, "a 1/8 stone in stone coalesces straight back");

        // 3. Chipping a 1/8 piece out of a normal stone and putting it back.
        x = OX + 20;
        world.setBlock(new BlockPos(x, OY, OZ), stone, Block.UPDATE_ALL);
        check(w.remove(-3, x << 3, OY << 3, OZ << 3) == null && world.getBlockState(new BlockPos(x, OY, OZ)).getBlock() == GBBlocks.SPLIT,
                "chip a 1/8 piece out of a stone");
        Info<BlockState> rest = w.classify(-3, (x << 3) + 7, (OY << 3) + 7, (OZ << 3) + 7);
        check(rest.kind() == Kind.COVERED && rest.owner().k() == -1 && rest.state() == stone, "the rest stays stone at 1/2 (" + rest + ")");
        check(w.place(-3, x << 3, OY << 3, OZ << 3, stone, false) == null && world.getBlockState(new BlockPos(x, OY, OZ)) == stone,
                "refilling the hole gives one normal stone again");

        // 4. A 2x block covers 8 world cells; a forced normal block into it removes it whole.
        int bx = (OX + 22) >> 1, by = OY >> 1, bz = OZ >> 1;
        check(w.place(1, bx, by, bz, stone, false) == null, "place a 2x stone");
        int covers = 0;
        for (int dx = 0; dx < 2; dx++) for (int dy = 0; dy < 2; dy++) for (int dz = 0; dz < 2; dz++)
            if (world.getBlockState(new BlockPos((bx << 1) + dx, (by << 1) + dy, (bz << 1) + dz)).getBlock() == GBBlocks.COVER) covers++;
        check(covers == 8, "a 2x block covers its 8 world cells (" + covers + ")");
        check(w.place(0, bx << 1, by << 1, bz << 1, Blocks.DIRT.defaultBlockState(), false) != null, "a normal block can't go into a 2x block unforced");
        check(w.place(0, bx << 1, by << 1, bz << 1, Blocks.DIRT.defaultBlockState(), true) == null
                && w.lattice(1).getBlockState(levelPos(w, 1, bx, by, bz)).isAir()
                && world.getBlockState(new BlockPos((bx << 1) + 1, (by << 1) + 1, (bz << 1) + 1)).isAir(), "forced, the 2x block goes whole");

        // 5. /setblock over a split cell (repair checked two ticks later).
        x = OX + 26;
        check(w.place(-2, x << 2, OY << 2, OZ << 2, torch, false) == null, "place a 1/4 torch");
        command(server, "setblock " + x + " " + OY + " " + OZ + " minecraft:dirt");
        check(world.getBlockState(new BlockPos(x, OY, OZ)).getBlock() == Blocks.DIRT, "/setblock replaced the split cell");
        noViolations(w, new Box(OX + 16, OY, OZ, OX + 26, OY + 2, OZ + 2), "scenarios 1-4 leave a valid tree");
    }

    private static void guard(ServerLevel world, LatticeWorld w) {
        LatticeLevel fine = w.lattice(-3);
        BlockState stone = Blocks.STONE.defaultBlockState();
        int x = OX + 30;
        world.setBlock(new BlockPos(x, OY, OZ), stone, Block.UPDATE_ALL);
        // Vanilla code in the 1/8 lattice can't write into a normal stone ...
        check(!fine.setBlock(levelPos(w, -3, x << 3, OY << 3, OZ << 3), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL),
                "a 1/8 write into a cell covered by a normal stone is refused");
        // ... but may claim room in normal air: the air splits.
        x = OX + 32;
        check(fine.setBlock(levelPos(w, -3, x << 3, OY << 3, OZ << 3), stone, Block.UPDATE_ALL)
                && world.getBlockState(new BlockPos(x, OY, OZ)).getBlock() == GBBlocks.SPLIT, "a 1/8 write into normal air splits the air");
        check(fine.setBlock(levelPos(w, -3, x << 3, OY << 3, OZ << 3), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL), "and can take it back");
        settle(w);
        check(world.getBlockState(new BlockPos(x, OY, OZ)).isAir(), "the emptied split coalesces at the end of the tick");
        check(!fine.addFreshEntity(new ItemEntity(fine, 0, 0, 0, new ItemStack(Items.STONE))), "lattice levels take no entities");

        // A 2x block may appear from vanilla code only where its whole volume is empty.
        LatticeLevel big = w.lattice(1);
        int bx = (OX + 34) >> 1, by = OY >> 1, bz = OZ >> 1;
        check(big.setBlock(levelPos(w, 1, bx, by, bz), stone, Block.UPDATE_ALL)
                && world.getBlockState(new BlockPos(bx << 1, by << 1, bz << 1)).getBlock() == GBBlocks.COVER, "a 2x write into empty space covers it");
        check(big.setBlock(levelPos(w, 1, bx, by, bz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)
                && world.getBlockState(new BlockPos(bx << 1, by << 1, bz << 1)).isAir(), "removing it uncovers the world");
        world.setBlock(new BlockPos((bx << 1) + 1, by << 1, bz << 1), stone, Block.UPDATE_ALL);
        check(!big.setBlock(levelPos(w, 1, bx, by, bz), stone, Block.UPDATE_ALL), "a 2x write over a normal stone is refused");
        noViolations(w, new Box(OX + 30, OY, OZ, OX + 36, OY + 2, OZ + 2), "guard scenarios leave a valid tree");
    }

    /** DESIGN.md 21.5 on the real levels: random operations, the touched area verified after each. */
    private static void propertyTest(LatticeWorld w) {
        for (long seed : new long[]{0x6B10C5L, 0x2BL, 0x5EEDL}) propertyRun(w, seed);
        noViolations(w, PROPERTY.inflate(1), "the property test area is valid as a whole");
    }

    private static void propertyRun(LatticeWorld w, long seed) {
        Random r = new Random(seed);
        BlockState[] palette = {Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(),
                Blocks.OAK_LOG.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.SHORT_GRASS.defaultBlockState(),
                Blocks.TORCH.defaultBlockState(), Blocks.CHEST.defaultBlockState()};
        int[] lattices = {-3, -3, -3, -2, -2, -1, -1, 0, 0, 1, 2, 3};
        int done = 0, bad = 0;
        w.takeTouched();
        for (int i = 0; i < 3000 && bad < 3; i++) {
            int k = lattices[r.nextInt(lattices.length)];
            int span = k >= 0 ? 8 >> k : 8 << -k;
            int x = cell(k, OX) + r.nextInt(span), y = cell(k, OY) + r.nextInt(span), z = cell(k, OZ) + r.nextInt(span);
            boolean removing = r.nextInt(4) == 0;
            BlockState state = removing ? Blocks.AIR.defaultBlockState() : palette[r.nextInt(palette.length)];
            boolean force = !removing && r.nextInt(3) == 0;
            String desc = (removing ? "remove" : "place " + state + (force ? " forced" : "")) + " at " + new Cell(k, x, y, z);
            LatticeWorld.DEBUG.clear();
            String result = removing ? w.remove(k, x, y, z) : w.place(k, x, y, z, state, force);
            if (result == null) done++;
            settle(w);
            Box touched = w.takeTouched();
            if (touched == null) continue;
            List<String> v = w.verify(touched.inflate(1));
            if (!v.isEmpty()) {
                bad++;
                check(false, "property op " + i + " (" + desc + " -> " + (result == null ? "done" : result) + ") broke the tree: "
                        + v.subList(0, Math.min(4, v.size())) + "; guard log: " + LatticeWorld.DEBUG);
            }
        }
        check(bad == 0 && done > 1500, "3000 random operations (seed " + seed + ") on the real levels keep the tree valid (" + done + " applied)");
    }

    private static void basin(LatticeWorld w) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        int x0 = WX << 3, y0 = WY << 3, z0 = WZ << 3;
        boolean ok = true;
        for (int dx = 0; dx < 8; dx++)
            for (int dz = 0; dz < 8; dz++) {
                ok &= w.place(-3, x0 + dx, y0, z0 + dz, stone, false) == null;
                boolean wall = dx == 0 || dz == 0 || dx == 7 || dz == 7;
                if (wall) ok &= w.place(-3, x0 + dx, y0 + 1, z0 + dz, stone, false) == null;
            }
        ok &= w.place(-3, x0 + 3, y0 + 1, z0 + 3, Blocks.WATER.defaultBlockState(), false) == null;
        check(ok, "build a 1/8 stone basin with a 1/8 water source");
    }

    private static void basinFlowed(LatticeWorld w) {
        LatticeLevel fine = w.lattice(-3);
        int x0 = WX << 3, y0 = WY << 3, z0 = WZ << 3;
        int flowing = 0;
        for (int dx = 1; dx < 7; dx++)
            for (int dz = 1; dz < 7; dz++)
                if (fine.getFluidState(levelPos(w, -3, x0 + dx, y0 + 1, z0 + dz)).is(Fluids.FLOWING_WATER)) flowing++;
        check(flowing >= 20, "1/8 water flows by vanilla rules over its basin (" + flowing + " of 35 cells flowing)");
        // Open the +x wall: the water now has somewhere to go.
        check(w.remove(-3, x0 + 7, y0 + 1, z0 + 3) == null, "open the basin wall");
    }

    private static void basinLeaked(LatticeWorld w) {
        LatticeLevel fine = w.lattice(-3);
        int x0 = WX << 3, y0 = WY << 3, z0 = WZ << 3;
        ServerLevel world = w.level();
        boolean outSplit = world.getBlockState(new BlockPos(WX + 1, WY, WZ)).getBlock() == GBBlocks.SPLIT;
        boolean outWater = !fine.getFluidState(levelPos(w, -3, x0 + 8, y0 + 1, z0 + 3)).isEmpty();
        check(outSplit && outWater, "1/8 water leaving the basin splits the normal air it flows into");
        boolean fell = world.getBlockState(new BlockPos(WX + 1, WY - 1, WZ)).getBlock() == GBBlocks.SPLIT;
        check(fell, "and falls on through the normal air below, splitting it too");
        check(w.remove(-3, x0 + 3, y0 + 1, z0 + 3) == null, "take the 1/8 source away");
    }

    private static void basinDried(LatticeWorld w) {
        ServerLevel world = w.level();
        boolean dry = true;
        for (int dy = -1; dy <= 0; dy++) dry &= world.getBlockState(new BlockPos(WX + 1, WY + dy, WZ)).isAir();
        check(dry, "once the water is gone, the split air coalesces back into normal air");
        check(world.getBlockState(new BlockPos(WX, WY, WZ)).getBlock() == GBBlocks.SPLIT, "the basin itself stays 1/8 stone");
    }

    private static void fixtures(MinecraftServer server, LatticeWorld w) {
        for (int k = -3; k <= 3; k++) {
            int x = FX + 16 * (k + 3);
            command(server, "gulliver_blocks place " + k + " " + x + " " + FY + " " + FZ + " " + BuiltInRegistries.BLOCK.getKey(Blocks.WOOL.pick(COLORS[k + 3])));
            Info<BlockState> info = w.classify(k, cell(k, x), cell(k, FY), cell(k, FZ));
            check(info.kind() == Kind.REAL && info.state().getBlock() == Blocks.WOOL.pick(COLORS[k + 3]), "/gulliver_blocks place puts a block at lattice " + k);
        }
        int x = cell(-3, FX + 10), y = cell(-3, FY), z = cell(-3, FZ + 10);
        check(w.place(-3, x, y, z, Blocks.FARMLAND.defaultBlockState(), false) == null
                && w.place(-3, x, y + 1, z, Blocks.WHEAT.defaultBlockState(), false) == null, "plant 1/8 wheat on 1/8 farmland");
        noViolations(w, new Box(FX - 1, FY - 1, FZ - 1, FX + 120, FY + 16, FZ + 16), "fixtures leave a valid tree");
    }

    // ------------------------------------------------------------------ phase 2

    private static void verifyPhase(MinecraftServer server, ServerLevel world, int t) {
        LatticeWorld w = LatticeWorld.of(world);
        int wx = cell(-3, FX + 10), wy = cell(-3, FY) + 1, wz = cell(-3, FZ + 10);
        if (t == 0) {
            boolean all = true;
            for (int k = -3; k <= 3; k++) {
                if (k == 0) continue;
                all &= server.getLevel(LatticeLevels.key(world.dimension(), k)) instanceof LatticeLevel;
            }
            check(all, "every lattice level of the Overworld came back after the restart");
            for (int k = -3; k <= 3; k++) {
                int x = FX + 16 * (k + 3);
                Info<BlockState> info = w.classify(k, cell(k, x), cell(k, FY), cell(k, FZ));
                check(info.kind() == Kind.REAL && info.state().getBlock() == Blocks.WOOL.pick(COLORS[k + 3]),
                        "the lattice " + k + " block survived the restart (" + info + ")");
            }
            BlockState wheat = w.classify(-3, wx, wy, wz).state();
            check(wheat.getBlock() == Blocks.WHEAT, "the 1/8 wheat survived the restart");
            noViolations(w, new Box(FX - 1, FY - 1, FZ - 1, FX + 120, FY + 16, FZ + 16), "the restored tree is valid");
            server.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 10_000, server);
            forceArea(world, FX, FZ, FX + 16, FZ + 16, true);
        } else if (t == 100) {
            LatticeLevel fine = w.lattice(-3);
            check(TicketMirror.appliedRadius(fine, wx >> 4, wz >> 4) == 2, "the wheat's 1/8 chunk is mirrored from its forced world chunk");
            BlockState wheat = w.classify(-3, wx, wy, wz).state();
            check(wheat.getBlock() == Blocks.WHEAT && wheat.getValue(CropBlock.AGE) > 0,
                    "1/8 wheat random-ticks and grows in its lattice (" + wheat + ")");
            server.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 3, server);
            forceArea(world, FX, FZ, FX + 16, FZ + 16, false);
            finish(server);
        }
    }
}
