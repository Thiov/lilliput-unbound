package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.hands.Beds;
import gulliverblocks.hands.Hands;
import gulliverblocks.item.WandItem;
import gulliverblocks.item.WandState;
import gulliverblocks.hands.LatticeAction;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.init.GBItems;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeLevels;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.mixin.LivingEntityBedAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * P4 rest, part of the P4 self-test (area index 4, rows z + 8 and z + 10):
 * the loader's break, attack and use events as real listeners see them
 * ({@link EventProbe}), the 12.2 push rule on lattice doors and on world
 * doors through vanilla's own path, beds and respawn points in a lattice,
 * held-down mining driven by the server through the action packet, and
 * the Lattice Wand (shrink and grow with contents, refusals). The Chisel
 * was removed (D271).
 */
final class SelfTestP4Rest {
    private static final int OX = SelfTestPart.origin(4), OY = 104, OZ = SelfTestPart.origin(4);
    private static final BlockState PLANKS = Blocks.OAK_PLANKS.defaultBlockState();

    private static Cell fine(int wx, int wz, int dx, int dy, int dz) {
        return new Cell(-3, (wx << 3) + dx, (OY << 3) + dy, (wz << 3) + dz);
    }

    private static final Cell EVT = fine(OX + 2, OZ + 8, 3, 0, 3);
    private static final Cell LEVER = fine(OX + 4, OZ + 8, 4, 0, 4);
    private static final Cell DOOR = fine(OX + 6, OZ + 8, 4, 0, 4);
    private static final Cell DOOR_TOP = new Cell(-3, DOOR.x(), DOOR.y() + 1, DOOR.z());
    private static final BlockPos WORLD_DOOR = new BlockPos(OX + 8, OY, OZ + 8);
    /** A world cell holding two 1/2 oak planks: held-down mining takes one (D123). */
    private static final BlockPos CHIP_B = new BlockPos(OX + 12, OY, OZ + 8);
    private static final Cell HALF_PIECE = new Cell(-1, (CHIP_B.getX() << 1) + 1, (CHIP_B.getY() << 1) + 1, (CHIP_B.getZ() << 1) + 1);
    private static final Cell HALF_BESIDE = new Cell(-1, HALF_PIECE.x() - 1, HALF_PIECE.y(), HALF_PIECE.z());
    /** A normal stone a 1/8 body's wand makes 1/8 (D283). */
    private static final BlockPos WAND_STONE = new BlockPos(OX + 14, OY, OZ + 10);
    private static final Cell BED_FOOT = fine(OX + 2, OZ + 10, 2, 0, 4);
    private static final Cell BED_HEAD = new Cell(-3, BED_FOOT.x() + 1, BED_FOOT.y(), BED_FOOT.z());
    private static final BlockPos CHEST = new BlockPos(OX + 6, OY, OZ + 10);
    private static final Cell BIG_CHEST = new Cell(1, CHEST.getX() >> 1, CHEST.getY() >> 1, CHEST.getZ() >> 1);
    private static final Cell PAIR_A = fine(OX + 10, OZ + 10, 2, 0, 2);
    private static final Cell PAIR_B = new Cell(-3, PAIR_A.x() + 1, PAIR_A.y(), PAIR_A.z());
    /** P4's own fixtures, still standing when this runs. */

    private SelfTestP4Rest() {}

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "P4 " + what);
    }

    private static Cell worldCell(BlockPos p) {
        return new Cell(0, p.getX(), p.getY(), p.getZ());
    }

    private static BlockPos worldPos(Cell c) {
        Cell w = c.ancestor(0);
        return new BlockPos(w.x(), w.y(), w.z());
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
        return at == null ? Blocks.VOID_AIR.defaultBlockState() : at.level().getBlockState(at.pos());
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) <= 1e-4D * Math.max(1.0D, Math.abs(b));
    }

    private static int diamonds(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        BlockEntity be = at == null ? null : at.level().getBlockEntity(at.pos());
        if (!(be instanceof Container box)) return -1;
        int n = 0;
        for (int i = 0; i < box.getContainerSize(); i++) if (box.getItem(i).is(Items.DIAMOND)) n += box.getItem(i).getCount();
        return n;
    }

    private static int dropped(ServerLevel world, Item item, int k) {
        int n = 0;
        for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(OX - 2, OY - 2, OZ - 4, OX + 16, OY + 4, OZ + 14)))
            if (e.getItem().is(item) && ItemScale.of(e.getItem()) == k) n += e.getItem().getCount();
        return n;
    }

    // ------------------------------------------------------------------ schedule

    static void place(ServerPlayer p, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            world.setBlock(WORLD_DOOR, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
            world.setBlock(WORLD_DOOR.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
            world.setBlock(CHEST, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(WAND_STONE, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (world.getBlockEntity(CHEST) instanceof Container box) box.setItem(0, new ItemStack(Items.DIAMOND, 3));
        } else if (tick == 1) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            BlockState bed = Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState().setValue(AbstractBedBlock.FACING, Direction.EAST);
            boolean ok = w.place(-3, EVT.x(), EVT.y(), EVT.z(), PLANKS, false) == null;
            ok &= w.place(-3, LEVER.x(), LEVER.y(), LEVER.z(), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR), false) == null;
            ok &= w.place(-3, DOOR.x(), DOOR.y(), DOOR.z(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), false) == null;
            ok &= w.place(-3, DOOR_TOP.x(), DOOR_TOP.y(), DOOR_TOP.z(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), false) == null;
            ok &= w.place(-3, BED_FOOT.x(), BED_FOOT.y(), BED_FOOT.z(), bed.setValue(AbstractBedBlock.PART, BedPart.FOOT), false) == null;
            ok &= w.place(-3, BED_HEAD.x(), BED_HEAD.y(), BED_HEAD.z(), bed.setValue(AbstractBedBlock.PART, BedPart.HEAD), false) == null;
            ok &= w.place(-3, PAIR_A.x(), PAIR_A.y(), PAIR_A.z(), Blocks.STONE.defaultBlockState(), false) == null;
            ok &= w.place(-3, PAIR_B.x(), PAIR_B.y(), PAIR_B.z(), Blocks.STONE.defaultBlockState(), false) == null;
            ok &= w.place(-1, HALF_PIECE.x(), HALF_PIECE.y(), HALF_PIECE.z(), PLANKS, false) == null;
            ok &= w.place(-1, HALF_BESIDE.x(), HALF_BESIDE.y(), HALF_BESIDE.z(), PLANKS, false) == null;
            check(ok, "rest: place the 1/8 planks, lever, door, bed, stones and 1/2 planks");
        } else if (tick == 8) {
            events(p, world, w);
        } else if (tick == 9) {
            pushRule(p, world, w);
        } else if (tick == 11) {
            mining(p, world, w);
        } else if (tick == 12) {
            wand(p, world, w);
        } else if (tick == 13) {
            beds(p, world, w);
        } else if (tick == 31) {
            int fine = dropped(world, Items.OAK_PLANKS, -3), half = dropped(world, Items.OAK_PLANKS, -1);
            check(fine == 1 && half == 1, "rest: the hand dropped one 1/8 oak planks and held-down mining one 1/2 oak planks (" + fine + ", " + half + ")");
        }
    }

    static void verify(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        Cell placed = new Cell(-1, (WAND_STONE.getX() << 1) + 1, (WAND_STONE.getY() + 1) << 1, (WAND_STONE.getZ() << 1) + 1);
        check(state(w, placed).is(Blocks.STONE), "rest: the 1/2 stone the wand placed is still there after the restart (" + state(w, placed) + ")");
        LatticeWorld.At head = w.at(BED_HEAD);
        if (head == null || !(head.level() instanceof LatticeLevel l) || !(state(w, BED_HEAD).getBlock() instanceof AbstractBedBlock)) {
            check(false, "rest: the 1/8 bed is back after the restart (" + state(w, BED_HEAD) + ")");
            return;
        }
        //#if MC >= 1.21.2
        p.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(l.dimension(), head.pos(), 0.0F, 0.0F), false), false);
        //#else
        //$$ p.setRespawnPosition(l.dimension(), head.pos(), 0.0F, false, false);
        //#endif
        TeleportTransition t = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
        check(t.newLevel() == world && !t.missingRespawnBlock() && t.position().distanceTo(center(BED_HEAD, Direction.UP)) < 1.0D,
                "rest: a respawn point stored as a lattice position resolves after the restart, in the world beside the 1/8 bed (" + t.newLevel() + " "
                        + t.position() + (t.missingRespawnBlock() ? " missing" : "") + ")");
    }

    // ------------------------------------------------------------------ loader events (D120)

    private static void events(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        Bodies.setTestSize(p, null);
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockPos at = worldPos(EVT);
        EventProbe.clear();
        EventProbe.cancelBreak = at;
        boolean broke = Hands.breakBlock(p, hit(EVT, Direction.UP));
        check(!broke && state(w, EVT).is(Blocks.OAK_PLANKS) && EventProbe.count("break", at) == 1,
                "rest: a cancelled loader break event keeps the 1/8 block; the listener saw the world and the world block ("
                        + broke + ", " + state(w, EVT) + ", " + EventProbe.SEEN + ")");
        EventProbe.clear();
        broke = Hands.breakBlock(p, hit(EVT, Direction.UP));
        check(broke && state(w, EVT).isAir() && EventProbe.count("break", at) == 1,
                "rest: the loader break event fires once for a broken 1/8 block, at its world block, player unframed (" + EventProbe.SEEN + ")");

        BlockPos lever = worldPos(LEVER);
        EventProbe.clear();
        EventProbe.cancelUse = lever;
        InteractionResult r = Hands.use(p, InteractionHand.MAIN_HAND, hit(LEVER, Direction.UP));
        check(!r.consumesAction() && !state(w, LEVER).getValue(LeverBlock.POWERED) && EventProbe.count("use", lever) == 1,
                "rest: a cancelled loader use event leaves the 1/8 lever alone (" + r + ", " + EventProbe.SEEN + ")");
        EventProbe.clear();
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(LEVER, Direction.UP));
        check(r.consumesAction() && state(w, LEVER).getValue(LeverBlock.POWERED) && EventProbe.count("use", lever) == 1,
                "rest: the loader use event fires for a used 1/8 lever, at its world block (" + r + ", " + EventProbe.SEEN + ")");

        p.setPos(lever.getX() + 0.5D, OY, lever.getZ() - 1.0D);
        EventProbe.clear();
        EventProbe.cancelAttack = lever;
        Hands.startMining(p, hit(LEVER, Direction.UP));
        check(Hands.miningProgress(p) == null && EventProbe.count("attack", lever) == 1,
                "rest: a cancelled loader attack event starts no mining (" + Hands.miningProgress(p) + ", " + EventProbe.SEEN + ")");
        EventProbe.clear();
        Hands.startMining(p, hit(LEVER, Direction.UP));
        check(Hands.miningProgress(p) != null && EventProbe.count("attack", lever) == 1, "rest: the loader attack event fires when mining starts ("
                + Hands.miningProgress(p) + ", " + EventProbe.SEEN + ")");
        Hands.abortMining(p);
        check(Hands.miningProgress(p) == null, "rest: letting go ends the mining action");
        EventProbe.clear();
    }

    // ------------------------------------------------------------------ the push rule (12.2, D122)

    private static void pushRule(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setShiftKeyDown(false);
        Bodies.setTestSize(p, null);
        InteractionResult r = Hands.use(p, InteractionHand.MAIN_HAND, hit(DOOR, Direction.SOUTH));
        check(r.consumesAction() && state(w, DOOR).getValue(DoorBlock.OPEN) && state(w, DOOR_TOP).getValue(DoorBlock.OPEN),
                "rest: a normal player pushes a 1/8 door open, both halves (q = 1/8; " + r + ", " + state(w, DOOR) + ")");
        Bodies.setTestSize(p, 64.0D);
        BlockState lever = state(w, LEVER);
        check(Hands.mayOperate(p, state(w, DOOR), -3) && !Hands.mayOperate(p, lever, -3),
                "rest: a 64x body still pushes a 1/8 door but can't flip a 1/8 lever (push has no lower limit)");

        BlockState worldDoor = world.getBlockState(WORLD_DOOR);
        Bodies.setTestSize(p, 0.125D);
        check(!Hands.mayOperate(p, worldDoor, 0) && Hands.mayOperate(p, Blocks.LEVER.defaultBlockState(), 0)
                        && !Hands.mayOperate(p, Blocks.OAK_TRAPDOOR.defaultBlockState(), 0) && !Hands.mayOperate(p, Blocks.OAK_FENCE_GATE.defaultBlockState(), 0),
                "rest: a 1/8 body can't push a normal door, trapdoor or fence gate (q = 8) but can use a normal lever");
        BlockHitResult doorHit = new BlockHitResult(Vec3.atCenterOf(WORLD_DOOR), Direction.SOUTH, WORLD_DOOR, false);
        InteractionResult v = p.gameMode.useItemOn(p, world, ItemStack.EMPTY, InteractionHand.MAIN_HAND, doorHit);
        check(!v.consumesAction() && !world.getBlockState(WORLD_DOOR).getValue(DoorBlock.OPEN),
                "rest: vanilla's own use path refuses the normal door to a 1/8 body (" + v + ")");
        Bodies.setTestSize(p, 0.5D);
        v = p.gameMode.useItemOn(p, world, ItemStack.EMPTY, InteractionHand.MAIN_HAND, doorHit);
        check(v.consumesAction() && world.getBlockState(WORLD_DOOR).getValue(DoorBlock.OPEN),
                "rest: a 1/2 body pushes the normal door open through vanilla's own path (q = 2; " + v + ")");
        Bodies.setTestSize(p, null);
    }

    /** Held-down mining through the action packet, advanced by the server (D123). */
    private static void mining(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        Bodies.setTestSize(p, null);
        p.setShiftKeyDown(false);
        ItemStack axe = new ItemStack(Items.WOODEN_AXE);
        p.setItemInHand(InteractionHand.MAIN_HAND, axe);
        p.setPos(CHIP_B.getX() + 0.5D, OY, CHIP_B.getZ() - 1.0D);
        float whole = PLANKS.getDestroyProgress(p, world, CHIP_B);
        LatticeBlockHitResult h = hit(HALF_PIECE, Direction.UP);
        LatticeAction.handle(LatticeAction.of(LatticeAction.START_MINING, h, InteractionHand.MAIN_HAND), p);
        Float first = Hands.miningProgress(p);
        check(first != null && near(first, 2.0D * whole), "rest: a 1/2 block comes off twice as fast as a normal block (ratio law; " + first
                + " vs " + whole + ")");
        int ticks = 1;
        Float done = first;
        while (done != null && done < 1.0F && ticks < 200) {
            done = Hands.tickMining(p);
            ticks++;
        }
        // the server adds the same float progress each tick until it reaches 1 (float sums can land just under it)
        int expected = -1;
        if (first != null && first > 0.0F) {
            float sum = 0.0F;
            expected = 0;
            while (sum < 1.0F && expected < 1000) {
                sum += first;
                expected++;
            }
        }
        check(done != null && done >= 1.0F && ticks == expected && Hands.miningProgress(p) == null && state(w, HALF_PIECE).isAir()
                        && state(w, HALF_BESIDE).is(Blocks.OAK_PLANKS) && axe.getDamageValue() == 1,
                "rest: the server advances held-down mining and breaks the 1/2 block after " + expected + " ticks, the other stays ("
                        + ticks + ", " + done + ", " + state(w, HALF_PIECE) + ")");

        LatticeAction.handle(LatticeAction.of(LatticeAction.START_MINING, hit(HALF_BESIDE, Direction.UP), InteractionHand.MAIN_HAND), p);
        boolean started = Hands.miningProgress(p) != null;
        LatticeAction.handle(LatticeAction.of(LatticeAction.ABORT_MINING, hit(HALF_BESIDE, Direction.UP), InteractionHand.MAIN_HAND), p);
        check(started && Hands.miningProgress(p) == null && state(w, HALF_BESIDE).is(Blocks.OAK_PLANKS), "rest: an abort packet ends mining, the block stays");
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
    }

    // ------------------------------------------------------------------ the Lattice Wand (9.4, D126)

    private static void wand(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        // D303: the wand places its loaded block at the dial's size and takes that block's volume
        Bodies.setTestSize(p, null);
        p.setShiftKeyDown(false);
        ItemStack wand = new ItemStack(GBItems.LATTICE_WAND);
        long eight = 8L * WandState.units(0);
        wand.set(gulliverblocks.init.GBComponents.WAND, WandState.EMPTY.withVolume("minecraft:stone", eight).withDial(-1));
        p.setItemInHand(InteractionHand.MAIN_HAND, wand);
        Cell stone = worldCell(WAND_STONE);
        // D401 (owner): the wand's place sound is the lattice's, scaled per listener like a hand placement (D288)
        ServerPlayer tinyEar = new ServerPlayer(world.getServer(), world,
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("gb_wand_ear".getBytes()), "gb_wand_ear"),
                net.minecraft.server.level.ClientInformation.createDefault());
        // both listeners beside the stone: a 0.5-volume sound carries 16 blocks, and the test player stands ~16.5 away
        net.minecraft.world.phys.Vec3 stood = p.position();
        p.setPos(WAND_STONE.getX() + 0.5D, OY, WAND_STONE.getZ() - 1.5D);
        tinyEar.setPos(p.getX() + 0.5D, p.getY(), p.getZ());
        Bodies.setTestSize(tinyEar, 0.125D);
        java.util.List<net.minecraft.network.protocol.game.ClientboundSoundPacket> heard = new java.util.ArrayList<>(), heardTiny = new java.util.ArrayList<>();
        gulliverblocks.lattice.LatticeEffects.TEST_LISTENERS.add(p);
        gulliverblocks.lattice.LatticeEffects.TEST_LISTENERS.add(tinyEar);
        gulliverblocks.lattice.LatticeEffects.probe = (who, packet) -> {
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundSoundPacket sp
                    && sp.getSound().value().location().getPath().endsWith(".place")) (who == tinyEar ? heardTiny : heard).add(sp);
        };
        InteractionResult r = Hands.use(p, InteractionHand.MAIN_HAND, hit(stone, Direction.UP));
        gulliverblocks.lattice.LatticeEffects.probe = null;
        gulliverblocks.lattice.LatticeEffects.TEST_LISTENERS.clear();
        Bodies.setTestSize(tinyEar, null);
        p.setPos(stood.x, stood.y, stood.z);
        check(heard.size() == 1 && heardTiny.size() == 1 && Math.abs(heard.get(0).getVolume() - 0.5F) < 1.0E-3F
                        && Math.abs(heardTiny.get(0).getVolume() - 4.0F) < 1.0E-3F && heardTiny.get(0).getPitch() < heard.get(0).getPitch(),
                "rest: the wand's 1/2 stone sounds like a hand placement, per listener: a normal player at 0.5 volume, a 1/8 one 4x louder and lower ("
                        + heard.stream().map(x -> x.getVolume() + "/" + x.getPitch()).toList() + ", "
                        + heardTiny.stream().map(x -> x.getVolume() + "/" + x.getPitch()).toList() + ")");
        Cell placed = new Cell(-1, (WAND_STONE.getX() << 1) + 1, (WAND_STONE.getY() + 1) << 1, (WAND_STONE.getZ() << 1) + 1);
        long left = WandItem.state(p.getMainHandItem()).volume();
        check(r.consumesAction() && state(w, placed).is(Blocks.STONE) && left == eight - WandState.units(-1),
                "rest: a wand loaded with 8 stone places a 1/2 stone on top and keeps 8 stone less one 1/2 (" + r + ", " + state(w, placed) + ", " + left + ")");
        p.getMainHandItem().set(gulliverblocks.init.GBComponents.WAND, WandItem.state(p.getMainHandItem()).withDial(1));
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(stone, Direction.UP));
        check(!r.consumesAction() && WandItem.state(p.getMainHandItem()).volume() == left,
                "rest: not enough stone left for a 2x stone: refused, nothing taken (" + r + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // D400 (owner): unloading in the inventory gives items at the dial's size, at most what the holder can carry
        ItemStack loaded = new ItemStack(GBItems.LATTICE_WAND);
        loaded.set(gulliverblocks.init.GBComponents.WAND, WandState.EMPTY.withVolume("minecraft:stone", eight).withDial(-1));
        p.getInventory().setItem(9, loaded);
        net.minecraft.world.inventory.Slot slot = p.inventoryMenu.getSlot(9);
        ItemStack[] cursor = {ItemStack.EMPTY};
        net.minecraft.world.entity.SlotAccess access = net.minecraft.world.entity.SlotAccess.of(() -> cursor[0], s -> cursor[0] = s);
        boolean took = loaded.getItem().overrideOtherStackedOnMe(loaded, ItemStack.EMPTY, slot, net.minecraft.world.inventory.ClickAction.SECONDARY, p, access);
        check(took && cursor[0].is(Items.STONE) && ItemScale.of(cursor[0]) == -1 && cursor[0].getCount() == 64
                        && WandItem.state(loaded).volume() == eight - 64L * WandState.units(-1),
                "rest: unloading a wand set to 1/2 gives 64 1/2 stone (" + cursor[0] + " scale " + ItemScale.of(cursor[0]) + ")");
        WandState dialed = WandState.EMPTY.withVolume("minecraft:stone", eight);
        boolean normal2x = WandItem.unloadLattice(p, dialed.withDial(1)) == 1;
        Bodies.setTestSize(p, 0.125D);
        boolean tinyCapped = WandItem.unloadLattice(p, dialed.withDial(1)) == 0, tinyOwn = WandItem.unloadLattice(p, dialed) == -3;
        Bodies.setTestSize(p, null);
        check(normal2x && tinyCapped && tinyOwn,
                "rest: unloading follows the dial (2x for a normal body), a 1/8 body set to 2x gets normal blocks (the most it can carry), unset gives its own size ("
                        + normal2x + ", " + tinyCapped + ", " + tinyOwn + ")");
        p.getInventory().setItem(9, ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ beds and respawn (9.5, D127)

    private static void beds(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        LatticeWorld.At head = w.at(BED_HEAD);
        if (head == null || !(head.level() instanceof LatticeLevel level)) {
            check(false, "rest: the 1/8 bed exists");
            return;
        }
        Vec3 bed = center(BED_HEAD, Direction.UP);
        p.setPos(bed.x - 0.2D, OY, bed.z - 0.25D);

        Bodies.setTestSize(p, null);
        InteractionResult r = Hands.use(p, InteractionHand.MAIN_HAND, hit(BED_HEAD, Direction.UP));
        //#if MC >= 1.21.2
        check(!r.consumesAction() && p.getRespawnConfig() == null && !Hands.mayOperate(p, state(w, BED_HEAD), -3),
        //#else
        //$$ check(!r.consumesAction() && p.getRespawnPosition() == null && !Hands.mayOperate(p, state(w, BED_HEAD), -3),
        //#endif
                "rest: a normal body can't sleep in a 1/8 bed (same lattice only; " + r + ")");

        Bodies.setTestSize(p, 0.125D);
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(BED_HEAD, Direction.UP));
        if (p.isSleeping()) p.stopSleeping();
        //#if MC >= 1.21.2
        ServerPlayer.RespawnConfig cfg = p.getRespawnConfig();
        check(r.consumesAction() && cfg != null && LatticeLevels.isLatticeKey(cfg.respawnData().dimension())
                        && cfg.respawnData().dimension() == level.dimension() && cfg.respawnData().pos().equals(head.pos()),
                "rest: a 1/8 body using the 1/8 bed stores its respawn point as a lattice position (" + r + ", " + cfg + ")");
        //#else
        //$$ // before 1.21.9 the respawn point is a dimension and a position of the player's own
        //$$ BlockPos cfg = p.getRespawnPosition();
        //$$ check(r.consumesAction() && cfg != null && LatticeLevels.isLatticeKey(p.getRespawnDimension())
        //$$                 && p.getRespawnDimension() == level.dimension() && cfg.equals(head.pos()),
        //$$         "rest: a 1/8 body using the 1/8 bed stores its respawn point as a lattice position (" + r + ", " + p.getRespawnDimension() + " " + cfg + ")");
        //#endif
        TeleportTransition t = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
        check(t.newLevel() == world && !t.missingRespawnBlock() && t.position().distanceTo(bed) < 1.0D,
                "rest: respawning from it puts the body in the world beside the 1/8 bed (" + t.newLevel() + " " + t.position()
                        + (t.missingRespawnBlock() ? " missing" : "") + ")");

        //#if MC >= 26.3
        boolean lay = Hands.framed(p, level, () -> p.startSleeping(head.pos()), false);
        //#else
        //$$ boolean lay = Hands.framed(p, level, () -> {
        //$$     p.startSleeping(head.pos());
        //$$     return true;
        //$$ }, false);
        //#endif
        Vec3 lying = p.position();
        check(lay && p.isSleeping() && Beds.sleepingIn(p) == level && p.level() == world && state(w, BED_HEAD).getValue(AbstractBedBlock.OCCUPIED)
                        && Math.abs(lying.x - bed.x) < 0.07D && Math.abs(lying.z - bed.z) < 0.07D && Math.abs(lying.y - bed.y) < 0.13D,
                "rest: the 1/8 body lies in the 1/8 bed: occupied, at the bed's place in the world (" + lay + ", " + lying + " vs " + bed + ")");
        boolean still = ((LivingEntityBedAccessor) p).gb$p4bCheckBedExists();
        check(still && p.level() == world && p.position().equals(lying), "rest: vanilla's bed check finds the bed in its lattice and leaves the sleeper where it is");
        p.stopSleeping();
        check(!p.isSleeping() && Beds.sleepingIn(p) == null && p.level() == world && !state(w, BED_HEAD).getValue(AbstractBedBlock.OCCUPIED)
                        && p.position().distanceTo(bed) < 0.75D,
                "rest: getting up frees the bed and stands the body beside it in the world (" + p.position() + ")");
        Bodies.setTestSize(p, null);
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
    }
}
