package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeAction;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * P4 self-test (area index 4): hands on a real (connectionless) player.
 * Break progress by the ratio law in the block's lattice, whole breaks,
 * sweeping (by a 4x body, D245), a tiny taking a normal block whole (D271) with drops at the right scale,
 * placing a 1/8 block item in its own frame (stairs face the player's way),
 * using a 1/8 lever with the 12.2 window, reach in frame units and the
 * serverbound packet's codec.
 */
public final class SelfTestP4 implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(4), OY = 104, OZ = SelfTestPart.origin(4);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    private static final Cell EIGHTH = new Cell(-3, ((OX + 4) << 3) + 3, OY << 3, ((OZ + 2) << 3) + 3);
    private static final Cell HALF = new Cell(-1, (OX + 6) << 1, OY << 1, (OZ + 2) << 1);
    private static final Cell SWEEP_A = new Cell(-3, ((OX + 8) << 3) + 1, OY << 3, ((OZ + 2) << 3) + 1);
    private static final Cell SWEEP_B = new Cell(-3, ((OX + 8) << 3) + 5, OY << 3, ((OZ + 2) << 3) + 5);
    /** Two 1/8 stones alone in a 4x cell (world x OX+12..15, z OZ+4..7): a 4x body's sweep (D245). */
    private static final Cell GIANT_A = new Cell(-3, ((OX + 13) << 3) + 1, OY << 3, ((OZ + 5) << 3) + 1);
    private static final Cell GIANT_B = new Cell(-3, ((OX + 14) << 3) + 5, OY << 3, ((OZ + 6) << 3) + 5);
    private static final Cell LEVER = new Cell(-3, ((OX + 4) << 3) + 4, OY << 3, ((OZ + 6) << 3) + 4);
    private static final Cell PLACED = new Cell(-3, ((OX + 2) << 3) + 4, OY << 3, ((OZ + 4) << 3) + 4);
    private static final Cell STAIRS = new Cell(-3, ((OX + 6) << 3) + 4, OY << 3, ((OZ + 4) << 3) + 4);
    private static final Cell CHEST = new Cell(-3, ((OX + 1) << 3) + 4, OY << 3, ((OZ + 1) << 3) + 4);
    private static final Cell TABLE = new Cell(-3, ((OX + 1) << 3) + 6, OY << 3, ((OZ + 1) << 3) + 4);
    private static final BlockPos WORLD_STONE = new BlockPos(OX + 2, OY, OZ + 2);
    private static final BlockPos CHIPPED = new BlockPos(OX + 10, OY, OZ + 2);

    private ServerPlayer player;

    @Override
    public String name() {
        return "P4 hands";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "P4 " + what);
    }

    private static Vec3 center(Cell c, Direction face) {
        double s = Math.scalb(1.0D, c.k());
        Vec3 mid = new Vec3((c.x() + 0.5D) * s, (c.y() + 0.5D) * s, (c.z() + 0.5D) * s);
        return mid.add(face.getStepX() * s * 0.5D, face.getStepY() * s * 0.5D, face.getStepZ() * s * 0.5D);
    }

    private static LatticeBlockHitResult hit(Cell c, Direction face) {
        return new LatticeBlockHitResult(center(c, face), face, c, false);
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? Blocks.VOID_AIR.defaultBlockState() : at.state();
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) <= 1e-5D * Math.max(1.0D, Math.abs(b));
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 14; x++)
                for (int z = OZ - 2; z <= OZ + 12; z++)
                    for (int y = OY - 1; y <= OY + 6; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(WORLD_STONE, STONE, Block.UPDATE_CLIENTS);
            world.setBlock(CHIPPED, STONE, Block.UPDATE_CLIENTS);
            player = player(server, world);
            codec();
        } else if (tick == 1) {
            // not at tick 0: the core test checks then that 1/8 tile 0 0 is still empty
            boolean ok = w.place(-3, EIGHTH.x(), EIGHTH.y(), EIGHTH.z(), STONE, false) == null;
            ok &= w.place(-1, HALF.x(), HALF.y(), HALF.z(), STONE, false) == null;
            ok &= w.place(-3, SWEEP_A.x(), SWEEP_A.y(), SWEEP_A.z(), STONE, false) == null;
            ok &= w.place(-3, SWEEP_B.x(), SWEEP_B.y(), SWEEP_B.z(), STONE, false) == null;
            ok &= w.place(-3, GIANT_A.x(), GIANT_A.y(), GIANT_A.z(), STONE, false) == null;
            ok &= w.place(-3, GIANT_B.x(), GIANT_B.y(), GIANT_B.z(), STONE, false) == null;
            ok &= w.place(-3, LEVER.x(), LEVER.y(), LEVER.z(), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR), false) == null;
            ok &= w.place(-3, CHEST.x(), CHEST.y(), CHEST.z(), Blocks.CHEST.defaultBlockState(), false) == null;
            ok &= w.place(-3, TABLE.x(), TABLE.y(), TABLE.z(), Blocks.CRAFTING_TABLE.defaultBlockState(), false) == null;
            check(ok, "place the 1/8 and 1/2 test blocks");
        } else if (tick == 3) {
            progress(world, w);
            reach();
        } else if (tick == 4) {
            breaking(w);
        } else if (tick == 5) {
            chipping(world, w);
        } else if (tick == 6) {
            placing(w);
        } else if (tick == 7) {
            using(w);
        } else if (tick == 30) {
            drops(world);
        } else if (tick == 420) {
            Bodies.setTestSize(player, null);
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
        }
        SelfTestP4Rest.place(player, world, w, tick);
    }

    /** A real server player without a connection (messages to it go nowhere). */
    private static ServerPlayer player(MinecraftServer server, ServerLevel world) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("gulliver_blocks_p4".getBytes()), "gb_p4"),
                ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }
        };
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
        return p;
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, true);
            player = player(server, world);
        }
        if (tick != 20) return;
        SelfTestP4Rest.verify(player, world, w);
        check(state(w, PLACED).is(Blocks.STONE), "the 1/8 stone placed by hand is still there after the restart (" + state(w, PLACED) + ")");
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 32, OZ + 32, false);
    }

    // ------------------------------------------------------------------ progress (9.2)

    private void progress(ServerLevel world, LatticeWorld w) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        float hand = STONE.getDestroyProgress(p, world, WORLD_STONE);
        Vec3 before = p.position();
        float eighth = Hands.progress(p, EIGHTH);
        check(p.position().equals(before) && p.level() == world, "the frame of a progress query leaves the player exactly as it was");
        check(near(eighth / hand, 8.0D), "a normal hand mines a 1/8 stone 8x faster (" + hand + " -> " + eighth + ")");
        float half = Hands.progress(p, HALF);
        check(near(half / hand, 2.0D), "a normal hand mines a 1/2 stone 2x faster (" + half + ")");

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        float pick = STONE.getDestroyProgress(p, world, WORLD_STONE);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.DIAMOND_PICKAXE), -3));
        float tinyPick = Hands.progress(p, EIGHTH);
        check(near(tinyPick, pick), "a 1/8 pickaxe on a 1/8 stone is vanilla (" + pick + " vs " + tinyPick + ")");

        // the frame really is the block's lattice while vanilla runs
        LatticeWorld.At at = w.at(EIGHTH);
        boolean[] seen = new boolean[1];
        if (at != null && at.level() instanceof LatticeLevel l) {
            Hands.framed(p, l, () -> {
                seen[0] = p.level() == l;
                return true;
            }, false);
        }
        check(seen[0], "a framed action runs with the player in the 1/8 level");

        // a 1/8 body with a 1/8 pickaxe takes normal stone whole (no carving, D271), at the ratio law's 1/8 of vanilla
        Bodies.setTestSize(p, 0.125D);
        Cell giant = new Cell(0, CHIPPED.getX(), CHIPPED.getY(), CHIPPED.getZ());
        Hands.Target t = Hands.target(p, w, giant, center(giant, Direction.UP), Direction.UP);
        check(t.mode() == Hands.Mode.WHOLE && t.cell().equals(giant), "a 1/8 body mining normal stone takes it whole, D271 (" + t + ")");
        float big = Hands.progress(p, t);
        check(near(big, pick / 8.0F), "at an eighth of vanilla's speed (" + big + " vs " + pick + " / 8)");
        Bodies.setTestSize(p, null);
        Hands.Target single = Hands.target(p, w, SWEEP_A, center(SWEEP_A, Direction.UP), Direction.UP);
        check(single.mode() == Hands.Mode.WHOLE && single.cell().equals(SWEEP_A), "a normal body mines a 1/8 block on its own, D245 (" + single + ")");
        Bodies.setTestSize(p, 4.0D);
        Hands.Target sweep = Hands.target(p, w, GIANT_A, center(GIANT_A, Direction.UP), Direction.UP);
        check(sweep.mode() == Hands.Mode.SWEEP && sweep.cell().equals(GIANT_A.ancestor(2)), "a 4x body mining 1/8 content sweeps its 4x cell (" + sweep + ")");
        Bodies.setTestSize(p, null);
        check(Hands.target(p, w, HALF, center(HALF, Direction.UP), Direction.UP).mode() == Hands.Mode.WHOLE, "a 1/2 block is mined whole");
    }

    private void reach() {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        Vec3 eye = p.getEyePosition();
        check(Hands.inReach(p, eye.add(3.0D, 0, 0)) && !Hands.inReach(p, eye.add(20.0D, 0, 0)), "a normal body reaches 3 blocks, not 20");
        Bodies.setTestSize(p, 0.125D);
        eye = p.getEyePosition();
        check(Hands.inReach(p, eye.add(0.5D, 0, 0)) && !Hands.inReach(p, eye.add(3.0D, 0, 0)),
                "a 1/8 body reaches 4.5 1/8-blocks (0.5 blocks yes, 3 blocks no)");
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ breaking

    private void breaking(LatticeWorld w) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        check(Hands.breakBlock(p, hit(HALF, Direction.UP)) && state(w, HALF).isAir(), "a normal player breaks a 1/2 stone whole (" + state(w, HALF) + ")");
        check(Hands.breakBlock(p, hit(SWEEP_A, Direction.UP)) && state(w, SWEEP_A).isAir() && !state(w, SWEEP_B).isAir(),
                "a normal player breaks one 1/8 stone, the other in the world cell stays (D245)");
        check(Hands.breakBlock(p, hit(SWEEP_B, Direction.UP)) && state(w, SWEEP_B).isAir(), "and then the other");
        Bodies.setTestSize(p, 4.0D);
        // a pickaxe of the body's own scale (a normal one would wear 16x per use in a 4x hand, 10.2)
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.DIAMOND_PICKAXE), 2));
        check(Hands.breakBlock(p, hit(GIANT_A, Direction.UP)) && state(w, GIANT_A).isAir() && state(w, GIANT_B).isAir(),
                "a 4x body's swing sweeps both 1/8 stones of its 4x cell");
        check(p.getMainHandItem().getDamageValue() <= 2, "a sweep wears the tool once (" + p.getMainHandItem().getDamageValue() + ")");
        Bodies.setTestSize(p, null);
    }

    private void chipping(ServerLevel world, LatticeWorld w) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, 0.125D);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.DIAMOND_PICKAXE), -3));
        Cell block = new Cell(0, CHIPPED.getX(), CHIPPED.getY(), CHIPPED.getZ());
        boolean broke = Hands.breakBlock(p, hit(block, Direction.UP));
        check(broke && world.getBlockState(CHIPPED).isAir() && w.classify(0, block.x(), block.y(), block.z()).kind() == Kind.REAL,
                "a 1/8 body breaks the normal stone whole, nothing is carved out of it (D271; " + world.getBlockState(CHIPPED) + ")");
        Bodies.setTestSize(p, null);
    }

    // ------------------------------------------------------------------ placing (9.3)

    private void placing(LatticeWorld w) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.STONE, 2), -3));
        Cell floor = new Cell(0, OX + 2, OY - 1, OZ + 4);
        Vec3 at = new Vec3(OX + 2 + 4.5D / 8.0D, OY, OZ + 4 + 4.5D / 8.0D);
        InteractionResult r = Hands.place(p, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(at, Direction.UP, floor, false));
        check(r.consumesAction() && state(w, PLACED).is(Blocks.STONE) && p.getMainHandItem().getCount() == 1,
                "a 1/8 stone item places a 1/8 stone on top of the floor in its own frame (" + r + ", " + state(w, PLACED) + ")");

        p.setYRot(-90.0F);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.OAK_STAIRS), -3));
        Vec3 at2 = new Vec3(OX + 6 + 4.5D / 8.0D, OY, OZ + 4 + 4.5D / 8.0D);
        InteractionResult r2 = Hands.place(p, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(at2, Direction.UP, new Cell(0, OX + 6, OY - 1, OZ + 4), false));
        BlockState stairs = state(w, STAIRS);
        check(r2.consumesAction() && stairs.is(Blocks.OAK_STAIRS) && stairs.getValue(StairBlock.FACING) == Direction.EAST,
                "1/8 stairs face the way the player looks, as vanilla (" + stairs + ")");

        Bodies.setTestSize(p, 64.0D);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(Items.STONE), -3));
        InteractionResult r3 = Hands.place(p, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(at, Direction.UP, floor, false));
        check(!r3.consumesAction(), "a body 64x bigger can't place a 1/8 block (handling window)");
        Bodies.setTestSize(p, null);
        p.setYRot(0.0F);
    }

    // ------------------------------------------------------------------ using (9.5)

    private void using(LatticeWorld w) {
        ServerPlayer p = player;
        Bodies.setTestSize(p, null);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        InteractionResult r = Hands.use(p, InteractionHand.MAIN_HAND, hit(LEVER, Direction.UP));
        BlockState lever = state(w, LEVER);
        check(r.consumesAction() && lever.is(Blocks.LEVER) && lever.getValue(LeverBlock.POWERED),
                "a normal player flips a 1/8 lever, vanilla in its lattice (" + r + ", " + lever + ")");
        menus(w);
        Bodies.setTestSize(p, 2.0D);
        InteractionResult r2 = Hands.use(p, InteractionHand.MAIN_HAND, hit(LEVER, Direction.UP));
        check(!r2.consumesAction() && state(w, LEVER).getValue(LeverBlock.POWERED), "a 2x body can't flip a 1/8 lever (q = 1/16)");
        Bodies.setTestSize(p, null);
    }

    private void menus(LatticeWorld w) {
        ServerPlayer p = player;
        LatticeWorld.At chest = w.at(CHEST);
        LatticeWorld.At table = w.at(TABLE);
        net.minecraft.world.level.block.entity.BlockEntity be = chest == null ? null : chest.level().getBlockEntity(chest.pos());
        if (!(be instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity c) || table == null) {
            check(false, "the 1/8 chest and crafting table exist (" + be + ")");
            return;
        }
        net.minecraft.world.inventory.CraftingMenu menu = new net.minecraft.world.inventory.CraftingMenu(0, p.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(table.level(), table.pos()));
        Bodies.setTestSize(p, null);
        check(c.stillValid(p) && menu.stillValid(p), "a normal player 2 blocks away keeps a 1/8 chest and crafting table open (frame units)");
        Bodies.setTestSize(p, 0.125D);
        check(!c.stillValid(p) && !menu.stillValid(p), "a 1/8 player 2 blocks (16 1/8-blocks) away loses them");
        Bodies.setTestSize(p, null);
        // Owner play-test 6: a crafting table in the world crashed the server on the menu's first tick
        // (the range mixin handed ContainerLevelAccess a null, which it wraps in Optional.of).
        // No block is written (the test region's cells belong to lattices): vanilla's own answer is the expectation.
        net.minecraft.world.level.Level world = p.level();
        BlockPos normal = p.blockPosition().above(3);
        boolean vanilla = world.getBlockState(normal).is(Blocks.CRAFTING_TABLE) && p.isWithinBlockInteractionRange(normal, 4.0D);
        net.minecraft.world.inventory.CraftingMenu worldMenu = new net.minecraft.world.inventory.CraftingMenu(1, p.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(world, normal));
        String answer;
        try {
            answer = String.valueOf(worldMenu.stillValid(p));
        } catch (RuntimeException e) {
            answer = e.toString();
        }
        check(String.valueOf(vanilla).equals(answer), "a crafting menu of a world block answers vanilla's range check, no crash (" + answer + ")");
    }

    // ------------------------------------------------------------------ drops (P5 export)

    private static int scaled(ServerLevel world, BlockPos at, Item item, int k) {
        return scaledNear(world, at, item, k, 0.5D);
    }

    private static int scaledNear(ServerLevel world, BlockPos at, Item item, int k, double r) {
        int n = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(r)))
            if (e.getItem().is(item) && ItemScale.of(e.getItem()) == k) n += e.getItem().getCount();
        return n;
    }

    private static String where(ServerLevel world, BlockPos at) {
        StringBuilder b = new StringBuilder();
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(6.0D)))
            b.append(' ').append(e.getItem()).append('@').append(ItemScale.of(e.getItem())).append(' ').append(e.position());
        return b.toString();
    }

    private void drops(ServerLevel world) {
        // The drop flies with vanilla's random velocity for ~25 ticks and was seen landing 0.18 inside
        // a 0.5 margin, so count within 1.5 blocks (no other 1/2 cobblestone is dropped that close).
        BlockPos halfAt = new BlockPos(OX + 6, OY, OZ + 2);
        int half = scaledNear(world, halfAt, Items.COBBLESTONE, -1, 1.5D);
        check(half == 1, "the 1/2 stone dropped one 1/2 cobblestone in the world (" + half + (half == 1 ? "" : ";" + where(world, halfAt)) + ")");
        // Count the 1/8 cobblestones together: two single breaks and the 4x sweep's two. The 1/8 body's normal stone
        // drops a normal cobblestone, as with Gulliver alone (D301; it was carried at 1/8 under D247).
        int fine = 0, normal = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(OX - 2, OY - 2, OZ - 4, OX + 18, OY + 4, OZ + 14))) {
            if (!e.getItem().is(Items.COBBLESTONE)) continue;
            if (ItemScale.of(e.getItem()) == -3) fine += e.getItem().getCount();
            if (ItemScale.of(e.getItem()) == 0 && e.blockPosition().closerThan(CHIPPED, 2.5D)) normal += e.getItem().getCount();
        }
        check(fine == 4 && normal == 1, "two single breaks and the 4x sweep dropped four 1/8 cobblestones, the tiny's normal stone one normal"
                + " cobblestone (" + fine + ", " + normal + (fine == 4 && normal == 1 ? "" : ";" + where(world, CHIPPED)) + ")");
    }

    // ------------------------------------------------------------------ packet

    private void codec() {
        LatticeBlockHitResult h = new LatticeBlockHitResult(new Vec3(OX + 0.25D, OY + 0.125D, OZ + 0.5D), Direction.EAST,
                new Cell(-3, 7, -9, 11), true);
        LatticeAction a = LatticeAction.of(LatticeAction.USE, h, InteractionHand.OFF_HAND);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        a.write(buf);
        LatticeAction b = LatticeAction.read(buf);
        LatticeBlockHitResult back = b.hit();
        check(a.equals(b) && back.cell().equals(h.cell()) && back.getLocation().equals(h.getLocation()) && back.getDirection() == Direction.EAST
                && back.isInside(), "the lattice action packet round-trips (" + b + ")");
    }
}
