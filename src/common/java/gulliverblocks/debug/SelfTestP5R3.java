package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.Escalation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Round 3 of the P5 self-test (area index 2, rows z + 40 .. z + 56): the
 * coarse-light shell (light doesn't pass a normal wall in the 1/8 engine and
 * follows the wall when it goes and comes back), {@code useOn} items on
 * lattice blocks and scaled items on world blocks (flint and steel, bone
 * meal, hoe, axe, the 12.2 window, a container's scale), buckets in their
 * own lattice (from 1/8, normal and 2x sources), lava ignition across
 * scales, and piston glue on split cells.
 */
final class SelfTestP5R3 {
    private static final int O = SelfTestPart.origin(2), Y = 104, FY = Y << 3;
    /** Rows (world z): light and items, fluids, lava, glue. */
    private static final int ZA = O + 40, ZB = O + 44, ZC = O + 48, ZG = O + 54;
    private static final Box AREA = new Box(O - 4, Y - 2, O + 36, O + 64, Y + 8, O + 60);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    /** The wall the 1/8 torch stands at, and the fine cell right behind it. */
    private static final int WALL_X = O + 3;
    private static final Cell TORCH = new Cell(-3, (WALL_X << 3) - 1, FY, (ZA << 3) + 4);
    private static final Cell BEHIND = new Cell(-3, (WALL_X + 1) << 3, FY, (ZA << 3) + 4);
    private static final Cell TILLED = fine(O + 20, ZA, 3, 0, 3), LOG = fine(O + 26, ZA, 3, 0, 3);
    /** Glue: the piston, and the three split cells around its slime block. */
    private static final int GX = O + 4;

    private static ServerPlayer player;

    private SelfTestP5R3() {}

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "P5 round 3: " + what);
    }

    private static Cell fine(int wx, int wz, int dx, int dy, int dz) {
        return new Cell(-3, (wx << 3) + dx, FY + dy, (wz << 3) + dz);
    }

    private static Cell up(Cell c) {
        return new Cell(c.k(), c.x(), c.y() + 1, c.z());
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? Blocks.VOID_AIR.defaultBlockState() : at.level().getBlockState(at.pos());
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState state) {
        return w.place(c.k(), c.x(), c.y(), c.z(), state, false) == null;
    }

    private static Vec3 center(Cell c, Direction face) {
        double s = Math.scalb(1.0D, c.k());
        Vec3 mid = new Vec3((c.x() + 0.5D) * s, (c.y() + 0.5D) * s, (c.z() + 0.5D) * s);
        return face == null ? mid : mid.add(face.getStepX() * s * 0.5D, face.getStepY() * s * 0.5D, face.getStepZ() * s * 0.5D);
    }

    private static LatticeBlockHitResult hit(Cell c, Direction face) {
        return new LatticeBlockHitResult(center(c, face), face, c, false);
    }

    private static BlockHitResult worldHit(BlockPos pos, double height) {
        return new BlockHitResult(new Vec3(pos.getX() + 0.5D, pos.getY() + height, pos.getZ() + 0.5D), Direction.UP, pos, false);
    }

    private static ItemStack scaled(Item item, int k) {
        return ItemScale.with(new ItemStack(item), k);
    }

    private static void hold(ItemStack stack, Double size) {
        Bodies.setTestSize(player, size);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private static ItemStack held() {
        return player.getItemInHand(InteractionHand.MAIN_HAND);
    }

    /** Stands the player two blocks west of a point, looking at it. */
    private static void aim(Vec3 target) {
        player.setPos(target.x - 1.5D, Y, target.z);
        Vec3 from = player.getEyePosition();
        double dx = target.x - from.x, dy = target.y - from.y, dz = target.z - from.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        player.setXRot(Mth.wrapDegrees((float) -(Mth.atan2(dy, h) * (180.0D / Math.PI))));
        player.setYRot(Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F));
    }

    private static int light(LatticeWorld w, Cell c) {
        LatticeLevel l = w.tileAt(-3, c.x(), c.z());
        return l == null ? -1 : l.getLightEngine().getLayerListener(LightLayer.BLOCK).getLightValue(l.levelPos(c.x(), c.y(), c.z()));
    }

    // ------------------------------------------------------------------ phases

    static void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int t) {
        if (t == 1) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int x = AREA.minX(); x < AREA.maxX(); x++)
                for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                    for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(p.set(x, y, z), y == Y - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            player = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gulliver_blocks_p5r3".getBytes()), "gb_p5r3"),
                    ClientInformation.createDefault()) {
                @Override
                public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
                }
            };
            player.setPos(O + 0.5D, Y, ZA + 0.5D);
            lightSetup(world, w);
            items(world, w);
            buckets(world, w);
            lava(world, w);
            glueSetup(world, w);
            Bodies.setTestSize(player, null);
            SelfTest.noViolations(w, AREA, "P5 round 3 fixtures leave a valid tree");
        } else if (t == 3) {
            world.setBlock(new BlockPos(GX - 1, Y, ZG), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        } else if (t == 14) {
            int near = light(w, new Cell(-3, TORCH.x() - 1, TORCH.y(), TORCH.z())), behind = light(w, BEHIND);
            check(near == 13 && behind == 0, "a 1/8 torch at a normal stone wall lights its own side (" + near
                    + ") and nothing behind the wall in the 1/8 light engine (" + behind + ", was 5 through the wall)");
            world.setBlock(new BlockPos(WALL_X, Y, ZA), AIR, Block.UPDATE_ALL);
        } else if (t == 26) {
            int behind = light(w, BEHIND);
            check(behind == 5, "... the wall's middle block removed, the 1/8 light goes through the hole: 14 - 9 = 5 behind it (" + behind + ")");
            world.setBlock(new BlockPos(WALL_X, Y, ZA), STONE, Block.UPDATE_ALL);
            glueCheck(world, w);
        } else if (t == 38) {
            int behind = light(w, BEHIND);
            check(behind == 0, "... the block put back, it is dark behind the wall again (" + behind + ")");
            SelfTest.noViolations(w, AREA, "P5 round 3 area valid at the end");
        } else if (t == 470) {
            SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
        }
    }

    static void verify(ServerLevel world, LatticeWorld w, int t) {
        if (t == 0) SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
        if (t != 20) return;
        int near = light(w, new Cell(-3, TORCH.x() - 1, TORCH.y(), TORCH.z())), behind = light(w, BEHIND);
        check(near == 13 && behind == 0, "after the restart the 1/8 torch still lights its side of the wall only (" + near + ", " + behind + ")");
        check(state(w, LOG).is(Blocks.STRIPPED_OAK_LOG), "after the restart the 1/8 log stripped with a normal axe is still stripped (" + state(w, LOG) + ")");
        check(state(w, fine(GX + 2, ZG - 1, 3, 0, 7)).is(Blocks.STONE), "after the restart the split cell dragged by the slime block is where it went");
        SelfTest.noViolations(w, AREA, "P5 round 3 area valid after the restart");
        SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
    }

    // ------------------------------------------------------------------ 1. the coarse-light shell (D150)

    private static void lightSetup(ServerLevel world, LatticeWorld w) {
        for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy < 2; dy++) world.setBlock(new BlockPos(WALL_X, Y + dy, ZA + dz), STONE, Block.UPDATE_ALL);
        boolean ok = put(w, TORCH, Blocks.TORCH.defaultBlockState());
        // content behind the wall, so that the 1/8 lattice holds data (and light) there
        ok &= put(w, new Cell(-3, BEHIND.x() + 4, BEHIND.y(), BEHIND.z()), STONE);
        check(ok, "a 1/8 torch at a normal stone wall, a 1/8 stone behind it");
    }

    // ------------------------------------------------------------------ 2. useOn items (D151)

    private static void items(ServerLevel world, LatticeWorld w) {
        // normal flint and steel on a 1/8 stone
        Cell stone = fine(O + 8, ZA, 3, 0, 3);
        put(w, stone, STONE);
        hold(new ItemStack(Items.FLINT_AND_STEEL), null);
        InteractionResult r = Hands.use(player, InteractionHand.MAIN_HAND, hit(stone, Direction.UP));
        check(r.consumesAction() && state(w, up(stone)).is(Blocks.FIRE) && held().getDamageValue() == 1,
                "a normal flint and steel on a 1/8 stone lights a 1/8 fire on it and wears by one (" + r + ", " + state(w, up(stone)) + ", wear " + held().getDamageValue() + ")");
        w.remove(-3, stone.x(), stone.y() + 1, stone.z());

        // a 1/8 flint and steel on a normal block, on vanilla's own path: a 1/8 fire on the block's slice
        BlockPos planks = new BlockPos(O + 11, Y, ZA);
        world.setBlock(planks, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
        hold(scaled(Items.FLINT_AND_STEEL, -3), 0.125D);
        r = player.gameMode.useItemOn(player, world, held(), InteractionHand.MAIN_HAND, worldHit(planks, 1.0D));
        Cell flame = new Cell(-3, (planks.getX() << 3) + 4, (Y + 1) << 3, (planks.getZ() << 3) + 4);
        check(r.consumesAction() && state(w, flame).is(Blocks.FIRE) && world.getBlockState(planks).is(Blocks.OAK_PLANKS)
                        && world.getBlockState(planks.above()).getBlock() == GBBlocks.SPLIT && ItemScale.of(held()) == -3 && held().getDamageValue() == 1,
                "a 1/8 flint and steel on a normal plank block lights a 1/8 fire on its slice, not a normal fire (" + r + ", " + state(w, flame) + ", above "
                        + world.getBlockState(planks.above()) + ")");
        w.remove(-3, flame.x(), flame.y(), flame.z());
        world.setBlock(planks, AIR, Block.UPDATE_ALL);

        // normal bone meal on 1/8 wheat
        Cell soil = fine(O + 14, ZA, 3, 0, 3), wheat = up(soil);
        put(w, soil, Blocks.FARMLAND.defaultBlockState());
        put(w, wheat, Blocks.WHEAT.defaultBlockState());
        hold(new ItemStack(Items.BONE_MEAL, 8), null);
        r = Hands.use(player, InteractionHand.MAIN_HAND, hit(wheat, Direction.UP));
        BlockState grown = state(w, wheat);
        check(r.consumesAction() && grown.is(Blocks.WHEAT) && grown.getValue(CropBlock.AGE) > 0 && held().getCount() == 7,
                "normal bone meal grows a 1/8 wheat by vanilla's rule, one use (" + r + ", " + grown + ", " + held().getCount() + " left)");

        // 1/2 bone meal on normal wheat, on vanilla's path: through the wheat's slice, one use in eight works (Appendix B)
        BlockPos field = new BlockPos(O + 17, Y, ZA);
        world.setBlock(field, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(field.above(), Blocks.WHEAT.defaultBlockState(), Block.UPDATE_ALL);
        hold(scaled(Items.BONE_MEAL, -1), 0.5D);
        int uses = 0;
        while (uses < 600 && world.getBlockState(field.above()).is(Blocks.WHEAT) && world.getBlockState(field.above()).getValue(CropBlock.AGE) < 7) {
            held().setCount(8);
            player.gameMode.useItemOn(player, world, held(), InteractionHand.MAIN_HAND, worldHit(field.above(), 0.05D));
            if (held().getCount() != 7) break;
            uses++;
        }
        BlockState crop = world.getBlockState(field.above());
        // "one use in eight" judged over many uses (the world seed is fixed, so a count to age 7 was a fixed draw that
        // failed whenever other parts changed the random sequence): 240 uses on a fresh age-0 wheat, expect ~30 that grow it
        int grew = 0;
        for (int i = 0; i < 240; i++) {
            world.setBlock(field.above(), Blocks.WHEAT.defaultBlockState(), Block.UPDATE_ALL);
            held().setCount(8);
            player.gameMode.useItemOn(player, world, held(), InteractionHand.MAIN_HAND, worldHit(field.above(), 0.05D));
            BlockState after = world.getBlockState(field.above());
            if (after.is(Blocks.WHEAT) && after.getValue(CropBlock.AGE) > 0) grew++;
        }
        check(crop.is(Blocks.WHEAT) && crop.getValue(CropBlock.AGE) == 7 && uses >= 1 && uses < 600 && ItemScale.of(held()) == -1 && grew >= 12 && grew <= 60,
                "1/2 bone meal on a normal wheat grows it through its slice with one use in eight (age 7 after " + uses + " uses; "
                        + grew + " of 240 uses grew a fresh wheat, " + crop + ")");

        // a normal hoe tills 1/8 dirt; a 1/8 hoe does nothing to normal dirt
        put(w, TILLED, Blocks.DIRT.defaultBlockState());
        hold(new ItemStack(Items.IRON_HOE), null);
        r = Hands.use(player, InteractionHand.MAIN_HAND, hit(TILLED, Direction.UP));
        check(r.consumesAction() && state(w, TILLED).is(Blocks.FARMLAND), "a normal hoe tills a 1/8 dirt block (" + r + ", " + state(w, TILLED) + ")");
        BlockPos dirt = new BlockPos(O + 23, Y, ZA);
        world.setBlock(dirt, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        hold(scaled(Items.IRON_HOE, -3), 0.125D);
        r = player.gameMode.useItemOn(player, world, held(), InteractionHand.MAIN_HAND, worldHit(dirt, 1.0D));
        check(!r.consumesAction() && world.getBlockState(dirt).is(Blocks.DIRT) && held().getDamageValue() == 0,
                "a 1/8 hoe can't till a normal dirt block: it only reaches its slice (" + r + ", " + world.getBlockState(dirt) + ")");

        // a normal axe strips a 1/8 log
        Cell log = LOG;
        put(w, log, Blocks.OAK_LOG.defaultBlockState());
        hold(new ItemStack(Items.IRON_AXE), null);
        r = Hands.use(player, InteractionHand.MAIN_HAND, hit(log, Direction.NORTH));
        check(r.consumesAction() && state(w, log).is(Blocks.STRIPPED_OAK_LOG), "a normal axe strips a 1/8 log (" + r + ", " + state(w, log) + ")");

        // 12.2: a 16x body can't work on a 1/8 block (q = 1/128)
        Cell far = fine(O + 29, ZA, 3, 0, 3);
        put(w, far, STONE);
        hold(new ItemStack(Items.FLINT_AND_STEEL), 16.0D);
        r = Hands.use(player, InteractionHand.MAIN_HAND, hit(far, Direction.UP));
        check(!r.consumesAction() && state(w, up(far)).isAir(), "a 16x body's flint and steel does nothing on a 1/8 stone (12.2: " + r + ", " + state(w, up(far)) + ")");

        // a container emptied by placing keeps its scale: a 1/8 powder snow bucket leaves a 1/8 bucket
        hold(scaled(Items.POWDER_SNOW_BUCKET, -3), 0.125D);
        r = Hands.use(player, InteractionHand.MAIN_HAND, hit(far, Direction.UP));
        check(r.consumesAction() && state(w, up(far)).is(Blocks.POWDER_SNOW) && held().is(Items.BUCKET) && ItemScale.of(held()) == -3,
                "a 1/8 powder snow bucket places 1/8 powder snow and leaves a 1/8 bucket (" + r + ", " + state(w, up(far)) + ", " + held() + " scale " + ItemScale.of(held()) + ")");
        Bodies.setTestSize(player, null);
    }

    // ------------------------------------------------------------------ 3. buckets in their own lattice (D152, D153)

    private static InteractionResult useBucket(ServerLevel world, ItemStack bucket, Vec3 target) {
        hold(bucket, null);
        aim(target);
        return player.gameMode.useItem(player, world, held(), InteractionHand.MAIN_HAND);
    }

    private static void buckets(ServerLevel world, LatticeWorld w) {
        // a 1/8 bucket takes a 1/8 source
        Cell water = fine(O + 2, ZB, 3, 0, 3);
        put(w, water, Blocks.WATER.defaultBlockState());
        InteractionResult r = useBucket(world, scaled(Items.BUCKET, -3), center(water, null));
        check(r.consumesAction() && held().is(Items.WATER_BUCKET) && ItemScale.of(held()) == -3 && !state(w, water).getFluidState().isSource(),
                "a normal body's 1/8 bucket takes a 1/8 water source: a 1/8 water bucket, the source gone (" + r + ", " + held() + " scale "
                        + ItemScale.of(held()) + ", " + state(w, water) + ")");

        // ... and empties it as a 1/8 source
        Cell block = fine(O + 5, ZB, 3, 0, 3);
        put(w, block, STONE);
        r = useBucket(world, scaled(Items.WATER_BUCKET, -3), center(block, null));
        int sources = 0;
        for (Direction d : Direction.values()) {
            Cell n = new Cell(-3, block.x() + d.getStepX(), block.y() + d.getStepY(), block.z() + d.getStepZ());
            if (state(w, n).getFluidState().isSource() && state(w, n).is(Blocks.WATER)) sources++;
        }
        check(r.consumesAction() && sources == 1 && held().is(Items.BUCKET) && ItemScale.of(held()) == -3
                        && world.getBlockState(new BlockPos(O + 5, Y, ZB)).getBlock() == GBBlocks.SPLIT,
                "a 1/8 water bucket emptied on a 1/8 stone leaves one 1/8 source and a 1/8 bucket (" + r + ", " + sources + " source, " + held() + " scale "
                        + ItemScale.of(held()) + ")");
        for (Direction d : Direction.values()) w.remove(-3, block.x() + d.getStepX(), block.y() + d.getStepY(), block.z() + d.getStepZ());

        // a 1/8 bucket takes one 1/8 source out of a normal source (P5's rule, now from a player's hand)
        BlockPos pool = new BlockPos(O + 8, Y, ZB);
        world.setBlock(pool, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
        r = useBucket(world, scaled(Items.BUCKET, -3), Vec3.atCenterOf(pool));
        check(r.consumesAction() && held().is(Items.WATER_BUCKET) && ItemScale.of(held()) == -3 && world.getBlockState(pool).getBlock() == GBBlocks.SPLIT,
                "a 1/8 bucket takes a 1/8 source out of a normal water source, which splits (" + r + ", " + held() + ", " + world.getBlockState(pool) + ")");
        w.remove(0, pool.getX(), pool.getY(), pool.getZ());

        // a normal bucket takes one normal source out of a 2x source: the other seven stay as normal sources
        int bx = (O + 12) >> 1, bz = ZB >> 1;
        check(w.place(1, bx, Y >> 1, bz, Blocks.WATER.defaultBlockState(), false) == null, "place a 2x water source");
        SelfTest.settle(w);
        r = useBucket(world, new ItemStack(Items.BUCKET), new Vec3((bx << 1) + 0.5D, Y + 1.5D, (bz << 1) + 0.5D));
        int[] left = count(world, bx, bz, Fluids.WATER);
        LatticeLevel big = w.lattice(1);
        check(r.consumesAction() && held().is(Items.WATER_BUCKET) && ItemScale.of(held()) == 0 && left[0] == 7 && left[1] == 1
                        && big != null && big.rawState(big.levelPos(bx, Y >> 1, bz)).isAir(),
                "a normal bucket takes a normal source out of a 2x water source: 7 normal sources and a hole are left, no 2x block ("
                        + r + ", " + held() + ", " + left[0] + " sources, " + left[1] + " air)");
        clear(w, bx, bz);

        // a 1/8 bucket takes a 1/8 source out of a 2x lava source: 7 normal sources, 511 eighths
        bx = (O + 16) >> 1;
        check(w.place(1, bx, Y >> 1, bz, Blocks.LAVA.defaultBlockState(), false) == null, "place a 2x lava source");
        SelfTest.settle(w);
        r = useBucket(world, scaled(Items.BUCKET, -3), new Vec3((bx << 1) + 0.5D, Y + 1.5D, (bz << 1) + 0.5D));
        left = count(world, bx, bz, Fluids.LAVA);
        check(r.consumesAction() && held().is(Items.LAVA_BUCKET) && ItemScale.of(held()) == -3 && left[0] == 7 && left[2] == 1,
                "a 1/8 bucket takes a 1/8 source out of a 2x lava source: 7 normal sources and one split cell are left (" + r + ", " + held() + ", "
                        + left[0] + " sources, " + left[2] + " split)");
        clear(w, bx, bz);
        SelfTest.settle(w);
    }

    /** Sources of a fluid, air cells and split cells among the 8 world cells of a 2x cell. */
    private static int[] count(ServerLevel world, int bx, int bz, net.minecraft.world.level.material.Fluid fluid) {
        int[] n = new int[3];
        for (int x = bx << 1; x < (bx << 1) + 2; x++)
            for (int y = Y; y < Y + 2; y++)
                for (int z = bz << 1; z < (bz << 1) + 2; z++) {
                    BlockState st = world.getBlockState(new BlockPos(x, y, z));
                    if (st.getBlock() == GBBlocks.SPLIT) n[2]++;
                    else if (st.isAir()) n[1]++;
                    else if (!(st.getBlock() instanceof gulliverblocks.block.LatticeMarkerBlock) && st.getFluidState().isSource() && st.getFluidState().getType().isSame(fluid)) n[0]++;
                }
        return n;
    }

    private static void clear(LatticeWorld w, int bx, int bz) {
        for (int x = bx << 1; x < (bx << 1) + 2; x++)
            for (int y = Y; y < Y + 2; y++)
                for (int z = bz << 1; z < (bz << 1) + 2; z++) w.remove(0, x, y, z);
    }

    // ------------------------------------------------------------------ 3. lava ignition across scales (D154)

    private static void lava(ServerLevel world, LatticeWorld w) {
        LatticeLevel fine = w.levelOrCreate(-3, O << 3, ZC << 3);
        RandomSource random = RandomSource.create(4711L);

        // 1/8 lava beside a normal plank block
        BlockPos planks = new BlockPos(O + 3, Y, ZC);
        world.setBlock(planks, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
        Cell lava = new Cell(-3, (planks.getX() << 3) - 1, FY, (ZC << 3) + 4);
        put(w, lava, Blocks.LAVA.defaultBlockState());
        BlockPos lavaPos = fine.levelPos(lava.x(), lava.y(), lava.z());
        Cell flame = null;
        int ticks = 0;
        for (; ticks < 400 && flame == null; ticks++) {
            Escalation.lavaTick(fine, lavaPos, random);
            flame = fire(w, lava);
        }
        boolean beside = flame != null && flame.x() == lava.x() && flame.y() > lava.y();
        boolean holds = flame != null && Blocks.FIRE.defaultBlockState().canSurvive(fine, fine.levelPos(flame.x(), flame.y(), flame.z()));
        check(beside && holds && world.getBlockState(planks).is(Blocks.OAK_PLANKS),
                "1/8 lava beside a normal plank block lights a 1/8 fire on the block's side, which holds there (" + flame + " after " + ticks + " lava ticks, holds " + holds + ")");
        int burn = 0;
        if (flame != null) {
            BlockPos firePos = fine.levelPos(flame.x(), flame.y(), flame.z());
            for (; burn < 40000 && world.getBlockState(planks).is(Blocks.OAK_PLANKS); burn++) Escalation.fireTick(fine, firePos, random);
        }
        check(flame != null && !world.getBlockState(planks).is(Blocks.OAK_PLANKS),
                "... and that fire takes the plank block by the fire row (odds 20/300 x 1/64 per tick: burnt after " + burn + " fire ticks, now " + world.getBlockState(planks) + ")");
        world.setBlock(planks, AIR, Block.UPDATE_ALL);
        clearFine(w, lava);

        // ... beside a normal stone: nothing
        BlockPos rock = new BlockPos(O + 7, Y, ZC);
        world.setBlock(rock, STONE, Block.UPDATE_ALL);
        Cell lava2 = new Cell(-3, (rock.getX() << 3) - 1, FY, (ZC << 3) + 4);
        put(w, lava2, Blocks.LAVA.defaultBlockState());
        BlockPos lava2Pos = fine.levelPos(lava2.x(), lava2.y(), lava2.z());
        for (int i = 0; i < 400; i++) Escalation.lavaTick(fine, lava2Pos, random);
        check(fire(w, lava2) == null, "1/8 lava beside a normal stone lights nothing (" + fire(w, lava2) + ")");
        clearFine(w, lava2);

        // normal lava beside a split cell with a 1/8 plank floor (64 of 512: one try in eight)
        BlockPos pool = new BlockPos(O + 11, Y, ZC), cell = pool.east();
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) put(w, new Cell(-3, (cell.getX() << 3) + dx, FY, (cell.getZ() << 3) + dz), Blocks.OAK_PLANKS.defaultBlockState());
        SelfTest.settle(w);
        world.setBlock(pool, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
        int tries = 0;
        for (; tries < 4000 && !world.getBlockState(cell.above()).is(Blocks.FIRE); tries++) Escalation.lavaTick(world, pool, random);
        boolean lit = world.getBlockState(cell.above()).is(Blocks.FIRE);
        check(lit && world.getBlockState(cell).getBlock() == GBBlocks.SPLIT && Blocks.FIRE.defaultBlockState().canSurvive(world, cell.above()),
                "normal lava beside a split cell with a 1/8 plank floor lights a normal fire on the cell, which holds there (after " + tries + " lava ticks)");
        world.setBlock(cell.above(), AIR, Block.UPDATE_ALL);
        world.setBlock(pool, AIR, Block.UPDATE_ALL);

        // ... with a 1/8 stone floor: nothing
        BlockPos pool2 = new BlockPos(O + 15, Y, ZC), cell2 = pool2.east();
        for (int dx = 0; dx < 8; dx++) for (int dz = 0; dz < 8; dz++) put(w, new Cell(-3, (cell2.getX() << 3) + dx, FY, (cell2.getZ() << 3) + dz), STONE);
        SelfTest.settle(w);
        world.setBlock(pool2, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
        boolean any = false;
        for (int i = 0; i < 1000; i++) {
            Escalation.lavaTick(world, pool2, random);
            any |= world.getBlockState(cell2.above()).is(Blocks.FIRE);
        }
        check(!any, "normal lava beside a split cell with a 1/8 stone floor lights nothing");
        world.setBlock(pool2, AIR, Block.UPDATE_ALL);
        SelfTest.settle(w);
    }

    /** A 1/8 fire within two cells of a 1/8 lava cell (up to three above), or null. */
    private static Cell fire(LatticeWorld w, Cell lava) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = 0; dy <= 3; dy++)
                for (int dz = -2; dz <= 2; dz++) {
                    Cell c = new Cell(-3, lava.x() + dx, lava.y() + dy, lava.z() + dz);
                    if (state(w, c).is(Blocks.FIRE)) return c;
                }
        return null;
    }

    private static void clearFine(LatticeWorld w, Cell lava) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = 0; dy <= 3; dy++)
                for (int dz = -2; dz <= 2; dz++) {
                    Cell c = new Cell(-3, lava.x() + dx, lava.y() + dy, lava.z() + dz);
                    BlockState st = state(w, c);
                    if (st.is(Blocks.FIRE) || st.is(Blocks.LAVA)) w.remove(-3, c.x(), c.y(), c.z());
                }
    }

    // ------------------------------------------------------------------ 4. piston glue (D155)

    private static void glueSetup(ServerLevel world, LatticeWorld w) {
        world.setBlock(new BlockPos(GX, Y, ZG), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        world.setBlock(new BlockPos(GX + 1, Y, ZG), Blocks.SLIME_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        // nothing under the slime: it would drag the floor along (and fail at vanilla's limit of 12)
        world.setBlock(new BlockPos(GX + 1, Y - 1, ZG), AIR, Block.UPDATE_ALL);
        // north of the slime: a 1/8 stone touching its face; south: a 1/8 stone that doesn't; above: a 1/8 honey block touching it
        boolean ok = put(w, fine(GX + 1, ZG - 1, 3, 0, 7), STONE);
        ok &= put(w, fine(GX + 1, ZG + 1, 3, 0, 4), STONE);
        ok &= put(w, fine(GX + 1, ZG, 3, 8, 3), Blocks.HONEY_BLOCK.defaultBlockState());
        check(ok, "a normal piston, a slime block and three split cells around it");
    }

    private static void glueCheck(ServerLevel world, LatticeWorld w) {
        boolean pushed = world.getBlockState(new BlockPos(GX + 2, Y, ZG)).is(Blocks.SLIME_BLOCK) && world.getBlockState(new BlockPos(GX + 1, Y, ZG)).is(Blocks.PISTON_HEAD);
        BlockState dragged = state(w, fine(GX + 2, ZG - 1, 3, 0, 7));
        check(pushed && dragged.is(Blocks.STONE) && world.getBlockState(new BlockPos(GX + 1, Y, ZG - 1)).isAir(),
                "a pushed slime block drags the split cell whose 1/8 stone touches its face (slime moved " + pushed + ", the stone is now " + dragged + ")");
        check(state(w, fine(GX + 1, ZG + 1, 3, 0, 4)).is(Blocks.STONE) && world.getBlockState(new BlockPos(GX + 2, Y, ZG + 1)).isAir(),
                "... leaves the split cell whose 1/8 stone doesn't touch it (" + state(w, fine(GX + 1, ZG + 1, 3, 0, 4)) + ")");
        check(state(w, fine(GX + 1, ZG, 3, 8, 3)).is(Blocks.HONEY_BLOCK) && world.getBlockState(new BlockPos(GX + 2, Y + 1, ZG)).isAir(),
                "... and the split cell that touches it with 1/8 honey only: slime and honey don't stick, across scales too (" + state(w, fine(GX + 1, ZG, 3, 8, 3)) + ")");
    }
}
