package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.hands.Beds;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeAction;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.init.GBItems;
import gulliverblocks.item.ChiselItem;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeLevels;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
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
 * the Chisel (cut sizes, chipping at the cut, held-down mining driven by
 * the server through the action packet) and the Lattice Wand (shrink and
 * grow with contents, refusals).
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
    private static final BlockPos CHIP_A = new BlockPos(OX + 10, OY, OZ + 8);
    private static final BlockPos CHIP_B = new BlockPos(OX + 12, OY, OZ + 8);
    private static final BlockPos SILK = new BlockPos(OX + 12, OY, OZ + 10);
    private static final Cell BED_FOOT = fine(OX + 2, OZ + 10, 2, 0, 4);
    private static final Cell BED_HEAD = new Cell(-3, BED_FOOT.x() + 1, BED_FOOT.y(), BED_FOOT.z());
    private static final BlockPos CHEST = new BlockPos(OX + 6, OY, OZ + 10);
    private static final Cell BIG_CHEST = new Cell(1, CHEST.getX() >> 1, CHEST.getY() >> 1, CHEST.getZ() >> 1);
    private static final Cell PAIR_A = fine(OX + 10, OZ + 10, 2, 0, 2);
    private static final Cell PAIR_B = new Cell(-3, PAIR_A.x() + 1, PAIR_A.y(), PAIR_A.z());
    /** P4's own fixtures, still standing when this runs. */
    private static final Cell OLD_EIGHTH = new Cell(-3, ((OX + 4) << 3) + 3, OY << 3, ((OZ + 2) << 3) + 3);
    private static final Cell OLD_CHEST = new Cell(-3, ((OX + 1) << 3) + 4, OY << 3, ((OZ + 1) << 3) + 4);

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
            world.setBlock(CHIP_A, PLANKS, Block.UPDATE_CLIENTS);
            world.setBlock(CHIP_B, PLANKS, Block.UPDATE_CLIENTS);
            world.setBlock(SILK, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            world.setBlock(WORLD_DOOR, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
            world.setBlock(WORLD_DOOR.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
            world.setBlock(CHEST, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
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
            check(ok, "rest: place the 1/8 planks, lever, door, bed and stones");
        } else if (tick == 8) {
            events(p, world, w);
        } else if (tick == 9) {
            pushRule(p, world, w);
        } else if (tick == 10) {
            chisel(p, world, w);
        } else if (tick == 11) {
            mining(p, world, w);
        } else if (tick == 12) {
            wand(p, world, w);
        } else if (tick == 13) {
            beds(p, world, w);
        } else if (tick == 31) {
            int fine = dropped(world, Items.OAK_PLANKS, -3), half = dropped(world, Items.OAK_PLANKS, -1);
            check(fine == 2 && half == 1, "rest: the hand and the chisel dropped two 1/8 oak planks and one 1/2 oak planks (" + fine + ", " + half + ")");
            check(dropped(world, Items.STONE, -3) == 1, "rest: the Silk Touch chisel's piece dropped as one 1/8 stone (" + dropped(world, Items.STONE, -3) + ")");
            check(dropped(world, Items.DIAMOND, 0) == 0 && dropped(world, Items.CHEST, 0) == 0, "rest: the wand dropped nothing while moving the chest");
        }
    }

    static void verify(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        check(state(w, BIG_CHEST).is(Blocks.CHEST) && diamonds(w, BIG_CHEST) == 3,
                "rest: the chest grown to 2x by the wand still holds its 3 diamonds after the restart (" + state(w, BIG_CHEST) + ", " + diamonds(w, BIG_CHEST) + ")");
        LatticeWorld.At head = w.at(BED_HEAD);
        if (head == null || !(head.level() instanceof LatticeLevel l) || !(state(w, BED_HEAD).getBlock() instanceof AbstractBedBlock)) {
            check(false, "rest: the 1/8 bed is back after the restart (" + state(w, BED_HEAD) + ")");
            return;
        }
        p.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(l.dimension(), head.pos(), 0.0F, 0.0F), false), false);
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

    // ------------------------------------------------------------------ the Chisel (9.4, D124, D125)

    private static void chisel(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        Bodies.setTestSize(p, null);
        p.setShiftKeyDown(false);
        int min = w.minLattice();
        ItemStack diamond = new ItemStack(GBItems.DIAMOND_CHISEL);
        check(ChiselItem.cut(new ItemStack(GBItems.FLINT_CHISEL), min) == -1 && ChiselItem.cut(new ItemStack(GBItems.IRON_CHISEL), min) == -2
                        && ChiselItem.cut(diamond, min) == -3 && ChiselItem.cut(new ItemStack(GBItems.NETHERITE_CHISEL), min) == Math.max(-5, min)
                        && ChiselItem.cut(new ItemStack(Items.DIAMOND_PICKAXE), min) == gulliverblocks.hands.Aim.NO_CUT,
                "rest: chisel tiers cut 1/2, 1/4, 1/8 and the finest enabled lattice; a pickaxe is no chisel");
        p.setItemInHand(InteractionHand.MAIN_HAND, diamond);

        Cell block = worldCell(CHIP_A);
        Hands.Target t = Hands.target(p, w, block, center(block, Direction.UP), Direction.UP);
        check(t.mode() == Hands.Mode.CHIP && t.cell().k() == -3, "rest: a normal body with a diamond chisel cuts a 1/8 piece out of normal planks (" + t + ")");
        boolean broke = Hands.breakBlock(p, hit(block, Direction.UP));
        Cell piece = new Cell(-3, (CHIP_A.getX() << 3) + 4, (CHIP_A.getY() << 3) + 7, (CHIP_A.getZ() << 3) + 4);
        Cell beside = new Cell(-3, piece.x() + 1, piece.y(), piece.z());
        Kind kind = w.classify(0, block.x(), block.y(), block.z()).kind();
        check(broke && kind == Kind.SPLIT && state(w, piece).isAir() && state(w, beside).is(Blocks.OAK_PLANKS) && diamond.getDamageValue() == 1,
                "rest: the chisel knocks the one 1/8 piece out, the rest stays, the chisel wears once (" + kind + ", " + state(w, piece) + ", "
                        + diamond.getDamageValue() + ")");

        Hands.Target fineBlock = Hands.target(p, w, OLD_EIGHTH, center(OLD_EIGHTH, Direction.UP), Direction.UP);
        Hands.Target chest = Hands.target(p, w, OLD_CHEST, center(OLD_CHEST, Direction.UP), Direction.UP);
        check(fineBlock.mode() == Hands.Mode.WHOLE && fineBlock.cell().equals(OLD_EIGHTH) && chest.mode() == Hands.Mode.WHOLE,
                "rest: a chisel never sweeps: a 1/8 stone and a 1/8 chest are taken whole (" + fineBlock + ", " + chest + ")");

        InteractionResult r = diamond.use(world, p, InteractionHand.MAIN_HAND);
        int finer = ChiselItem.cut(diamond, min);
        p.setShiftKeyDown(true);
        diamond.use(world, p, InteractionHand.MAIN_HAND);
        int coarser = ChiselItem.cut(diamond, min);
        p.setShiftKeyDown(false);
        check(r.consumesAction() && finer == -1 && coarser == -3, "rest: using the chisel steps its cut size (1/8 -> 1/2, with sneak back to 1/8; " + finer
                + ", " + coarser + ")");

        // Silk Touch: the piece drops as what it is (1/8 stone, not 1/8 cobblestone); checked with the drops at tick 31
        ItemStack silk = new ItemStack(GBItems.DIAMOND_CHISEL);
        silk.enchant(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
        p.setItemInHand(InteractionHand.MAIN_HAND, silk);
        check(Hands.breakBlock(p, hit(worldCell(SILK), Direction.UP)), "rest: a Silk Touch chisel cuts a 1/8 piece out of normal stone");
        p.setItemInHand(InteractionHand.MAIN_HAND, diamond);

        // the data that comes with the items: recipes and the enchanting tags (Silk Touch on a chisel)
        StringBuilder missing = new StringBuilder();
        for (String id : new String[]{"flint_chisel", "iron_chisel", "diamond_chisel", "netherite_chisel_smithing", "lattice_wand"}) {
            if (world.getServer().getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                    gulliverblocks.GulliverBlocks.id(id))).isEmpty()) missing.append(' ').append(id);
        }
        check(missing.isEmpty() && diamond.is(net.minecraft.tags.ItemTags.MINING_LOOT_ENCHANTABLE) && diamond.is(net.minecraft.tags.ItemTags.MINING_ENCHANTABLE)
                        && diamond.is(net.minecraft.tags.ItemTags.DURABILITY_ENCHANTABLE) && diamond.isEnchantable(),
                "rest: the chisel and wand recipes are loaded and a chisel takes mining enchantments (missing:" + missing + ")");
    }

    /** Held-down mining through the action packet, advanced by the server (D123). */
    private static void mining(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        Bodies.setTestSize(p, null);
        p.setShiftKeyDown(false);
        ItemStack flint = new ItemStack(GBItems.FLINT_CHISEL);
        p.setItemInHand(InteractionHand.MAIN_HAND, flint);
        p.setPos(CHIP_B.getX() + 0.5D, OY, CHIP_B.getZ() - 1.0D);
        Cell block = worldCell(CHIP_B);
        float whole = PLANKS.getDestroyProgress(p, world, CHIP_B);
        LatticeBlockHitResult h = hit(block, Direction.UP);
        LatticeAction.handle(LatticeAction.of(LatticeAction.START_MINING, h, InteractionHand.MAIN_HAND), p);
        Float first = Hands.miningProgress(p);
        check(first != null && near(first, 2.0D * whole), "rest: a 1/2 piece comes off a normal block twice as fast as the block (ratio law; " + first
                + " vs " + whole + ")");
        int ticks = 1;
        Float done = first;
        while (done != null && done < 1.0F && ticks < 200) {
            done = Hands.tickMining(p);
            ticks++;
        }
        int expected = first == null || first <= 0.0F ? -1 : (int) Math.ceil(1.0D / first - 1.0E-4D);
        Cell piece = new Cell(-1, (CHIP_B.getX() << 1) + 1, (CHIP_B.getY() << 1) + 1, (CHIP_B.getZ() << 1) + 1);
        Cell beside = new Cell(-1, piece.x() - 1, piece.y(), piece.z());
        check(done != null && done >= 1.0F && ticks == expected && Hands.miningProgress(p) == null && state(w, piece).isAir()
                        && state(w, beside).is(Blocks.OAK_PLANKS) && flint.getDamageValue() == 1,
                "rest: the server advances held-down mining and breaks the 1/2 piece after " + expected + " ticks (" + ticks + ", " + done + ", "
                        + state(w, piece) + ")");

        LatticeAction.handle(LatticeAction.of(LatticeAction.START_MINING, hit(beside, Direction.UP), InteractionHand.MAIN_HAND), p);
        boolean started = Hands.miningProgress(p) != null;
        LatticeAction.handle(LatticeAction.of(LatticeAction.ABORT_MINING, hit(beside, Direction.UP), InteractionHand.MAIN_HAND), p);
        check(started && Hands.miningProgress(p) == null && state(w, beside).is(Blocks.OAK_PLANKS), "rest: an abort packet ends mining, the piece stays");
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
    }

    // ------------------------------------------------------------------ the Lattice Wand (9.4, D126)

    private static void wand(ServerPlayer p, ServerLevel world, LatticeWorld w) {
        Bodies.setTestSize(p, null);
        p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GBItems.LATTICE_WAND));
        Cell chest = worldCell(CHEST);
        // the north face, low and to the west: the corner octant (west, bottom, north)
        LatticeBlockHitResult corner = new LatticeBlockHitResult(new Vec3(CHEST.getX() + 0.25D, OY + 0.25D, CHEST.getZ() + 0.0625D), Direction.NORTH, chest, false);
        InteractionResult r = Hands.use(p, InteractionHand.MAIN_HAND, corner);
        Cell half = new Cell(-1, CHEST.getX() << 1, CHEST.getY() << 1, CHEST.getZ() << 1);
        check(r.consumesAction() && state(w, half).is(Blocks.CHEST) && diamonds(w, half) == 3 && LatticeMarkerBlock.is(world.getBlockState(CHEST)),
                "rest: the wand shrinks a normal chest into the clicked corner as a 1/2 chest with its contents (" + r + ", " + state(w, half) + ", "
                        + diamonds(w, half) + ")");
        p.setShiftKeyDown(true);
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(half, Direction.UP));
        check(r.consumesAction() && world.getBlockState(CHEST).is(Blocks.CHEST) && diamonds(w, chest) == 3,
                "rest: sneaking, the wand grows the 1/2 chest back into a normal chest with its contents (" + r + ", " + world.getBlockState(CHEST) + ")");
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(chest, Direction.UP));
        check(r.consumesAction() && state(w, BIG_CHEST).is(Blocks.CHEST) && diamonds(w, BIG_CHEST) == 3 && LatticeMarkerBlock.is(world.getBlockState(CHEST)),
                "rest: and on into a 2x chest with its contents (" + r + ", " + state(w, BIG_CHEST) + ", " + diamonds(w, BIG_CHEST) + ")");

        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(PAIR_A, Direction.UP));
        check(!r.consumesAction() && state(w, PAIR_A).is(Blocks.STONE) && state(w, PAIR_B).is(Blocks.STONE),
                "rest: the wand doesn't grow a 1/8 stone into a 1/4 cell that holds another block (" + r + ")");
        p.setShiftKeyDown(false);
        if (w.minLattice() == -3) {
            r = Hands.use(p, InteractionHand.MAIN_HAND, hit(PAIR_A, Direction.UP));
            check(!r.consumesAction() && state(w, PAIR_A).is(Blocks.STONE), "rest: the wand doesn't shrink below the finest lattice (" + r + ")");
        }
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(BED_FOOT, Direction.UP));
        check(!r.consumesAction() && state(w, BED_FOOT).getBlock() instanceof AbstractBedBlock, "rest: the wand leaves two-part blocks (a bed) alone (" + r + ")");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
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
        check(!r.consumesAction() && p.getRespawnConfig() == null && !Hands.mayOperate(p, state(w, BED_HEAD), -3),
                "rest: a normal body can't sleep in a 1/8 bed (same lattice only; " + r + ")");

        Bodies.setTestSize(p, 0.125D);
        r = Hands.use(p, InteractionHand.MAIN_HAND, hit(BED_HEAD, Direction.UP));
        if (p.isSleeping()) p.stopSleeping();
        ServerPlayer.RespawnConfig cfg = p.getRespawnConfig();
        check(r.consumesAction() && cfg != null && LatticeLevels.isLatticeKey(cfg.respawnData().dimension())
                        && cfg.respawnData().dimension() == level.dimension() && cfg.respawnData().pos().equals(head.pos()),
                "rest: a 1/8 body using the 1/8 bed stores its respawn point as a lattice position (" + r + ", " + cfg + ")");
        TeleportTransition t = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
        check(t.newLevel() == world && !t.missingRespawnBlock() && t.position().distanceTo(bed) < 1.0D,
                "rest: respawning from it puts the body in the world beside the 1/8 bed (" + t.newLevel() + " " + t.position()
                        + (t.missingRespawnBlock() ? " missing" : "") + ")");

        boolean lay = Hands.framed(p, level, () -> p.startSleeping(head.pos()), false);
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
