package gulliverblocks.debug;

import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RedstoneSide;

/**
 * Round 6, redstone across scales (docs/status/R6-redstone.md, D330–D336; part index 21). Power through
 * a block of another scale reaches what is behind it at once: a 1/8 lever on a normal stone's side, at the
 * edge by the normal door, opens the door beside the stone, a normal lever on a split cell's 1/8 stone roof
 * opens the 1/8 door under it. Since round 12 a source's reach counts in its own scale (D427, part 34): a 1/8
 * repeater, torch and dust powering a normal stone no longer light the normal lamp on the stone's far side
 * (the 1/8 block each powers doesn't touch the lamp). Dust connects only where
 * the touching face offers a connection (a 1/8 line passing a normal stone leaves the lamp behind it
 * dark; normal dust doesn't bend into a split cell of 1/8 stone). Dust feeds dust across the seam both
 * ways, one step of decay per receiving wire, and goes dark when the source goes. Comparators read the
 * near face of a split cell, update when the 1/8 chest there fills, keep their redstone input facing a
 * split cell without containers, and a 1/8 comparator hears a normal chest fill.
 */
public final class SelfTestR6Redstone implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(21), OY = 104, OZ = SelfTestPart.origin(21);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 24, OY + 4, OZ + 20);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();

    // A: a 1/8 wall lever on normal stone A_STONE's north side (in the split cell north of it) at the east column, a
    // normal door east of the stone: the 1/8 block the lever powers touches the door (D427), and only the path through
    // the stone (D330) reaches the door (the lever's split cell doesn't touch it)
    private static final BlockPos A_STONE = new BlockPos(OX + 2, OY, OZ), A_DOOR = new BlockPos(OX + 3, OY, OZ);
    // A2: a split cell with a 1/8 stone roof, a 1/8 door under the roof, a normal lever on the roof
    private static final BlockPos A2_CELL = new BlockPos(OX + 2, OY, OZ + 4), A2_LEVER = A2_CELL.above();
    // B: a 1/8 repeater, torch and dust powering a normal stone with a normal lamp behind it, which the 1/8 blocks they
    // power don't touch (D427: the lamp stays dark)
    private static final BlockPos B1_CELL = new BlockPos(OX + 6, OY, OZ), B1_STONE = B1_CELL.east(), B1_LAMP = B1_STONE.east();
    private static final BlockPos B2_CELL = new BlockPos(OX + 6, OY, OZ + 4), B2_STONE = B2_CELL.above(), B2_LAMP = B2_STONE.east();
    private static final BlockPos B3_STONE = new BlockPos(OX + 6, OY, OZ + 8), B3_CELL = B3_STONE.above(), B3_LAMP = B3_STONE.east();
    // C: a 1/8 dust line passing a normal stone (lamp behind it); normal dust beside a split cell of 1/8 stone
    private static final BlockPos C_CELL = new BlockPos(OX + 2, OY, OZ + 8), C_STONE = C_CELL.east(), C_LAMP = C_STONE.east();
    private static final BlockPos C2_DUST = new BlockPos(OX + 10, OY, OZ + 8), C2_CELL = C2_DUST.east();
    // D: normal dust -> 1/8 dust, and 1/8 dust -> normal dust
    private static final BlockPos D1_BLOCK = new BlockPos(OX + 14, OY, OZ), D1_DUST = D1_BLOCK.east(), D1_CELL = D1_DUST.east();
    private static final BlockPos D2_CELL = new BlockPos(OX + 14, OY, OZ + 4), D2_DUST = D2_CELL.east(), D2_DUST2 = D2_DUST.east();
    // E: comparators. E1 reads a split cell with a 1/8 chest on its near face and a full one on its far face;
    // E2 faces a split cell holding a 1/8 redstone block; E3 is a 1/8 comparator reading a normal chest.
    private static final BlockPos E1_CELL = new BlockPos(OX + 2, OY, OZ + 12), E1_COMP = E1_CELL.east();
    private static final BlockPos E2_CELL = new BlockPos(OX + 2, OY, OZ + 16), E2_COMP = E2_CELL.east();
    private static final BlockPos E3_CHEST = new BlockPos(OX + 6, OY, OZ + 12), E3_CELL = E3_CHEST.east();

    private static final int BUILD = 2, FINE = 3, POWER = 6, CHECK = 24, FILLED = 30, OFF = 40, END = 50;
    private int e1Before = -1, e3Before = -1;

    @Override
    public String name() {
        return "R6 redstone";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R6 redstone: " + what);
    }

    /** The 1/8 wall lever on A_STONE's north side, at its east column (it powers the stone's 1/8 block by the door). */
    private static Cell aLever() {
        return fine(A_STONE.north(), 7, 3, 7);
    }

    /** The 1/8 cell (dx, dy, dz) of a world cell. */
    private static Cell fine(BlockPos world, int dx, int dy, int dz) {
        return new Cell(-3, (world.getX() << 3) + dx, (world.getY() << 3) + dy, (world.getZ() << 3) + dz);
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState state) {
        return w.place(c.k(), c.x(), c.y(), c.z(), state, true) == null;
    }

    private static LatticeWorld.At at(LatticeWorld w, Cell c) {
        return w.at(c);
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    private static int power(BlockState st) {
        return st.getBlock() instanceof RedstoneWireBlock ? st.getValue(RedstoneWireBlock.POWER) : -1;
    }

    private static int output(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof ComparatorBlockEntity c ? c.getOutputSignal() : -1;
    }

    private static boolean lit(ServerLevel world, BlockPos pos) {
        BlockState st = world.getBlockState(pos);
        return st.is(Blocks.REDSTONE_LAMP) && st.getValue(RedstoneLampBlock.LIT);
    }

    private static void fill(Container box, int slots) {
        for (int i = 0; i < slots; i++) box.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
    }

    private static BlockState door(Direction facing, DoubleBlockHalf half) {
        return Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing).setValue(DoorBlock.HALF, half);
    }

    private static BlockState comparator(Direction facing) {
        return Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, facing);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        } else if (tick == BUILD) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = AREA.minX(); x < AREA.maxX(); x++)
                for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                    for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            world.setBlock(A_STONE, STONE, Block.UPDATE_ALL);
            world.setBlock(A_DOOR, door(Direction.EAST, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
            world.setBlock(A_DOOR.above(), door(Direction.EAST, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
            for (BlockPos s : new BlockPos[]{B1_STONE, B2_STONE, B3_STONE, C_STONE}) world.setBlock(s, STONE, Block.UPDATE_ALL);
            for (BlockPos l : new BlockPos[]{B1_LAMP, B2_LAMP, B3_LAMP, C_LAMP}) world.setBlock(l, Blocks.REDSTONE_LAMP.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(C2_DUST.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(C2_DUST, Blocks.REDSTONE_WIRE.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(D1_DUST, Blocks.REDSTONE_WIRE.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(D2_DUST, Blocks.REDSTONE_WIRE.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(D2_DUST2, Blocks.REDSTONE_WIRE.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(E1_COMP, comparator(Direction.WEST), Block.UPDATE_ALL);
            world.setBlock(E2_COMP, comparator(Direction.WEST), Block.UPDATE_ALL);
            world.setBlock(E3_CHEST, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        } else if (tick == FINE) {
            boolean ok = put(w, aLever(), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.NORTH));
            for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) ok &= put(w, fine(A2_CELL, x, 7, z), STONE);
            ok &= put(w, fine(A2_CELL, 3, 4, 3), STONE);
            ok &= put(w, fine(A2_CELL, 3, 5, 3), door(Direction.EAST, DoubleBlockHalf.LOWER));
            ok &= put(w, fine(A2_CELL, 3, 6, 3), door(Direction.EAST, DoubleBlockHalf.UPPER));
            ok &= put(w, fine(B1_CELL, 7, 0, 3), Blocks.REPEATER.defaultBlockState().setValue(net.minecraft.world.level.block.RepeaterBlock.FACING, Direction.WEST));
            ok &= put(w, fine(B2_CELL, 3, 6, 3), STONE);
            ok &= put(w, fine(B3_CELL, 3, 0, 3), Blocks.REDSTONE_WIRE.defaultBlockState());
            for (int z = 1; z <= 5; z++) ok &= put(w, fine(C_CELL, 7, 0, z), Blocks.REDSTONE_WIRE.defaultBlockState());
            ok &= put(w, fine(C2_CELL, 0, 0, 3), STONE);
            for (int x = 0; x < 4; x++) ok &= put(w, fine(D1_CELL, x, 0, 3), Blocks.REDSTONE_WIRE.defaultBlockState());
            ok &= put(w, fine(D2_CELL, 7, 0, 3), Blocks.REDSTONE_WIRE.defaultBlockState());
            ok &= put(w, fine(E1_CELL, 7, 0, 3), Blocks.CHEST.defaultBlockState());
            ok &= put(w, fine(E1_CELL, 0, 0, 3), Blocks.CHEST.defaultBlockState());
            ok &= put(w, fine(E2_CELL, 7, 0, 3), Blocks.REDSTONE_BLOCK.defaultBlockState());
            ok &= put(w, fine(E3_CELL, 0, 0, 3), comparator(Direction.WEST));
            check(ok, "place the 1/8 levers, doors, repeater, stones, dust, chests and comparator");
        } else if (tick == POWER) {
            world.setBlock(A2_LEVER, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR), Block.UPDATE_ALL);
            boolean ok = put(w, fine(B1_CELL, 6, 0, 3), Blocks.REDSTONE_BLOCK.defaultBlockState());
            ok &= put(w, fine(B2_CELL, 3, 7, 3), Blocks.REDSTONE_TORCH.defaultBlockState());
            ok &= put(w, fine(B3_CELL, 2, 0, 3), Blocks.REDSTONE_BLOCK.defaultBlockState());
            ok &= put(w, fine(C_CELL, 7, 0, 0), Blocks.REDSTONE_BLOCK.defaultBlockState());
            ok &= put(w, fine(D2_CELL, 6, 0, 3), Blocks.REDSTONE_BLOCK.defaultBlockState());
            world.setBlock(D1_BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            LatticeWorld.At far = at(w, fine(E1_CELL, 0, 0, 3));
            if (far != null && far.level().getBlockEntity(far.pos()) instanceof Container box) fill(box, 27);
            check(ok, "power the 1/8 repeater, torch and dust lines");
        } else if (tick == CHECK) {
            checks(world, w);
        } else if (tick == FILLED) {
            int e1 = output(world, E1_COMP);
            LatticeWorld.At near = at(w, fine(E1_CELL, 7, 0, 3));
            int want = near == null ? -2 : near.state().getAnalogOutputSignal(near.level(), near.pos(), Direction.EAST);
            check(e1Before == 0 && e1 == want && want > 0, "a normal comparator updates when the 1/8 chest it reads fills (" + e1Before + " -> " + e1
                    + ", the chest's own output " + want + ")");
            LatticeWorld.At c3 = at(w, fine(E3_CELL, 0, 0, 3));
            int e3 = c3 == null ? -1 : output(c3.level(), c3.pos());
            int want3 = world.getBlockState(E3_CHEST).getAnalogOutputSignal(world, E3_CHEST, Direction.EAST);
            check(e3Before == 0 && e3 == want3 && want3 > 0, "a 1/8 comparator updates when the normal chest it reads fills (" + e3Before + " -> " + e3
                    + ", the chest's own output " + want3 + ")");
        } else if (tick == OFF) {
            LatticeWorld.At lever = at(w, aLever());
            if (lever != null) ((LeverBlock) Blocks.LEVER).pull(lever.state(), lever.level(), lever.pos(), null);
            check(!world.getBlockState(A_DOOR).getValue(DoorBlock.OPEN), "the normal door closes at once when the 1/8 lever is pulled back");
            BlockState big = world.getBlockState(A2_LEVER);
            if (big.is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(big, world, A2_LEVER, null);
            BlockState small = state(w, fine(A2_CELL, 3, 5, 3));
            check(small.is(Blocks.OAK_DOOR) && !small.getValue(DoorBlock.OPEN), "the 1/8 door closes at once when the normal lever is pulled back (" + small + ")");
            world.setBlock(D1_BLOCK, AIR, Block.UPDATE_ALL);
            w.remove(-3, fine(D2_CELL, 6, 0, 3).x(), fine(D2_CELL, 6, 0, 3).y(), fine(D2_CELL, 6, 0, 3).z());
        } else if (tick == OFF + 4) {
            int d1 = power(world.getBlockState(D1_DUST)), f1 = power(state(w, fine(D1_CELL, 0, 0, 3)));
            int f2 = power(state(w, fine(D2_CELL, 7, 0, 3))), d2 = power(world.getBlockState(D2_DUST)), d22 = power(world.getBlockState(D2_DUST2));
            check(d1 == 0 && f1 == 0 && f2 == 0 && d2 == 0 && d22 == 0, "dust on both sides of the seam goes dark when its source goes, no loop keeps it lit ("
                    + d1 + " " + f1 + ", " + f2 + " " + d2 + " " + d22 + ")");
        } else if (tick == END) {
            SelfTest.noViolations(w, AREA, "the R6 redstone area is a valid tree");
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
        }
    }

    private void checks(ServerLevel world, LatticeWorld w) {
        // 1. Power through a block of another scale, at once.
        LatticeWorld.At lever = at(w, aLever());
        boolean closed = !world.getBlockState(A_DOOR).getValue(DoorBlock.OPEN);
        if (lever != null && lever.state().is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(lever.state(), lever.level(), lever.pos(), null);
        check(closed && world.getBlockState(A_DOOR).getValue(DoorBlock.OPEN) && world.getBlockState(A_DOOR.above()).getValue(DoorBlock.OPEN),
                "a 1/8 lever on a normal stone's side, at the edge by the normal door, opens the door beside the stone at once (closed before "
                        + closed + ", " + world.getBlockState(A_DOOR) + ")");
        BlockState big = world.getBlockState(A2_LEVER);
        boolean smallClosed = state(w, fine(A2_CELL, 3, 5, 3)).is(Blocks.OAK_DOOR) && !state(w, fine(A2_CELL, 3, 5, 3)).getValue(DoorBlock.OPEN);
        if (big.is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(big, world, A2_LEVER, null);
        BlockState small = state(w, fine(A2_CELL, 3, 5, 3));
        check(big.is(Blocks.LEVER) && smallClosed && small.is(Blocks.OAK_DOOR) && small.getValue(DoorBlock.OPEN),
                "a normal lever on a split cell's 1/8 stone roof opens the 1/8 door under the roof at once (" + big + ", " + small + ")");
        // Since round 12 (D427) these flip: each 1/8 source powers one 1/8 block of the stone, and that block doesn't touch the lamp.
        BlockState rep = state(w, fine(B1_CELL, 7, 0, 3)), torch = state(w, fine(B2_CELL, 3, 7, 3)), dust = state(w, fine(B3_CELL, 3, 0, 3));
        check(rep.is(Blocks.REPEATER) && rep.getValue(net.minecraft.world.level.block.RepeaterBlock.POWERED) && !lit(world, B1_LAMP)
                        && world.getSignal(B1_STONE, Direction.WEST) == 0,
                "a powered 1/8 repeater pointing into a normal stone doesn't light the normal lamp on the stone's far side (" + rep + ", "
                        + world.getBlockState(B1_LAMP) + ")");
        check(torch.is(Blocks.REDSTONE_TORCH) && torch.getValue(net.minecraft.world.level.block.RedstoneTorchBlock.LIT) && !lit(world, B2_LAMP)
                        && world.getSignal(B2_STONE, Direction.WEST) == 0,
                "a lit 1/8 torch under the middle of a normal stone doesn't light the normal lamp beside the stone (" + torch + ", "
                        + world.getBlockState(B2_LAMP) + ")");
        check(power(dust) > 0 && !lit(world, B3_LAMP) && world.getSignal(B3_STONE, Direction.WEST) == 0,
                "lit 1/8 dust in the middle of a normal stone's top doesn't light the normal lamp beside the stone (" + dust + ", "
                        + world.getBlockState(B3_LAMP) + ")");

        // 2. Dust connects only where the face offers a connection.
        BlockState line = state(w, fine(C_CELL, 7, 0, 3));
        check(power(line) > 0 && line.getValue(RedstoneWireBlock.EAST) == RedstoneSide.NONE && !lit(world, C_LAMP)
                        && world.getBestNeighborSignal(C_LAMP) == 0,
                "a lit 1/8 dust line passing a normal stone doesn't bend into it, and the lamp behind the stone stays dark (" + line + ", "
                        + world.getBlockState(C_LAMP) + ")");
        BlockState normal = world.getBlockState(C2_DUST);
        check(power(normal) == 15 && normal.getValue(RedstoneWireBlock.EAST) == RedstoneSide.NONE,
                "normal dust doesn't bend into a split cell of 1/8 stone (" + normal + ")");

        // 3. Dust to dust, both ways, one step of decay per receiving wire.
        BlockState d1 = world.getBlockState(D1_DUST);
        int f0 = power(state(w, fine(D1_CELL, 0, 0, 3))), f3 = power(state(w, fine(D1_CELL, 3, 0, 3)));
        check(power(d1) == 15 && f0 == 14 && f3 == 11 && d1.getValue(RedstoneWireBlock.EAST) != RedstoneSide.NONE,
                "normal dust powers the 1/8 dust it touches across the seam: 15 -> 14, and 11 three 1/8 blocks on (" + d1 + ", " + f0 + ", " + f3 + ")");
        int g = power(state(w, fine(D2_CELL, 7, 0, 3)));
        BlockState d2 = world.getBlockState(D2_DUST);
        int d22 = power(world.getBlockState(D2_DUST2));
        check(g == 15 && power(d2) == 14 && d22 == 13 && d2.getValue(RedstoneWireBlock.WEST) != RedstoneSide.NONE,
                "1/8 dust powers the normal dust it touches across the seam: 15 -> 14 -> 13 (" + g + ", " + d2 + ", " + d22 + ")");

        // 4. Comparators.
        e1Before = output(world, E1_COMP);
        int analog = world.getBlockState(E1_CELL).getAnalogOutputSignal(world, E1_CELL, Direction.EAST);
        check(e1Before == 0 && analog == 0,
                "a normal comparator reads the near face of a split cell (an empty 1/8 chest), not the full one on the far face (output " + e1Before
                        + ", marker analog " + analog + ")");
        LatticeWorld.At near = at(w, fine(E1_CELL, 7, 0, 3));
        if (near != null && near.level().getBlockEntity(near.pos()) instanceof Container box) fill(box, 9);
        int e2 = output(world, E2_COMP);
        check(e2 == 15 && world.getBlockState(E2_COMP).getValue(ComparatorBlock.POWERED),
                "a comparator facing a split cell without containers keeps its redstone input: a 1/8 redstone block there gives 15 (" + e2 + ")");
        LatticeWorld.At c3 = at(w, fine(E3_CELL, 0, 0, 3));
        e3Before = c3 == null ? -1 : output(c3.level(), c3.pos());
        if (world.getBlockEntity(E3_CHEST) instanceof Container box) fill(box, 9);
        if (c3 != null && c3.level() instanceof LatticeLevel) check(c3.state().is(Blocks.COMPARATOR), "the 1/8 comparator stands (" + c3.state() + ")");
        check(world.getBlockState(E1_CELL).getBlock() == GBBlocks.SPLIT, "the comparator's cell is split");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
