package gulliverblocks.debug;

import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RedstoneSide;

/**
 * Round 8, redstone across scales (docs/status/R8-redstone.md, D381–D384; part index 28). Dust steps up and down
 * across scales as at one scale: normal dust climbs onto a normal block carrying 1/8 dust (UP toward it) and powers
 * it (15 → 14), and the 1/8 dust reaches back down (SIDE); normal dust steps down to 1/8 dust lying one tiny block
 * below its floor (SIDE) and is powered by it, the 1/8 dust climbing up to it (UP); both let go when the other dust
 * or the source goes.
 */
public final class SelfTestR8Redstone implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(28), OY = 104, OZ = SelfTestPart.origin(28);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 14, OY + 4, OZ + 14);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState RB = Blocks.REDSTONE_BLOCK.defaultBlockState(), WIRE = Blocks.REDSTONE_WIRE.defaultBlockState();

    // U: normal dust U_DUST (a redstone block west of it) beside normal stone U_STONE, 1/8 dust on U_STONE's top at its west edge
    private static final BlockPos U_DUST = new BlockPos(OX + 2, OY, OZ), U_STONE = U_DUST.east(), U_CELL = U_STONE.above();
    // D: normal dust D_DUST on a normal stone, east of it air, below that a split cell with 1/8 dust in its top layer at its west face
    private static final BlockPos D_DUST = new BlockPos(OX + 2, OY + 1, OZ + 4), D_CELL = D_DUST.east().below();

    private static final int BUILD = 2, FINE = 3, CHECK = 10, GONE = 16, END = 40;

    @Override
    public String name() {
        return "R8 redstone";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R8 redstone: " + what);
    }

    private static Cell fine(BlockPos world, int dx, int dy, int dz) {
        return new Cell(-3, (world.getX() << 3) + dx, (world.getY() << 3) + dy, (world.getZ() << 3) + dz);
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState state) {
        return w.place(c.k(), c.x(), c.y(), c.z(), state, true) == null;
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    /** Dust as a player places it: its connections from what it sees. */
    private static void wire(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Block.updateFromNeighbourShapes(WIRE, level, pos), Block.UPDATE_ALL);
    }

    private static boolean wire(LatticeWorld w, Cell c) {
        if (!put(w, c, WIRE)) return false;
        LatticeWorld.At a = w.at(c);
        if (a == null) return false;
        a.level().setBlock(a.pos(), Block.updateFromNeighbourShapes(a.level().getBlockState(a.pos()), a.level(), a.pos()), Block.UPDATE_ALL);
        return true;
    }

    private static RedstoneSide side(BlockState st, Direction d) {
        return st.getBlock() instanceof RedstoneWireBlock ? st.getValue(RedstoneWireBlock.PROPERTY_BY_DIRECTION.get(d)) : null;
    }

    private static int power(BlockState st) {
        return st.getBlock() instanceof RedstoneWireBlock ? st.getValue(RedstoneWireBlock.POWER) : -1;
    }

    private static Cell uDust() { return fine(U_CELL, 0, 0, 3); }
    private static Cell dDust() { return fine(D_CELL, 0, 7, 3); }
    private static Cell dPower() { return fine(D_CELL, 1, 7, 3); }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        } else if (tick == BUILD) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = AREA.minX(); x < AREA.maxX(); x++)
                for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                    for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            world.setBlock(U_STONE, STONE, Block.UPDATE_ALL);
            world.setBlock(U_DUST.west(), RB, Block.UPDATE_ALL);
            wire(world, U_DUST);
            world.setBlock(D_DUST.below(), STONE, Block.UPDATE_ALL);
            wire(world, D_DUST);
        } else if (tick == FINE) {
            boolean ok = wire(w, uDust());
            ok &= put(w, fine(D_CELL, 0, 6, 3), STONE);
            ok &= put(w, dPower(), RB);
            ok &= wire(w, dDust());
            check(ok, "place the 1/8 dust, stone and redstone block");
        } else if (tick == CHECK) {
            BlockState ud = world.getBlockState(U_DUST), uf = state(w, uDust());
            check(side(ud, Direction.EAST) == RedstoneSide.UP && side(uf, Direction.WEST) == RedstoneSide.SIDE,
                    "normal dust steps up onto a normal block carrying 1/8 dust (UP), the 1/8 dust reaches down to it (" + ud + "; " + uf + ")");
            check(power(ud) == 15 && power(uf) == 14, "normal dust (15) powers the 1/8 dust it steps up to: 14 (" + power(ud) + ", " + power(uf) + ")");
            BlockState dd = world.getBlockState(D_DUST), df = state(w, dDust());
            check(side(dd, Direction.EAST) == RedstoneSide.SIDE && side(df, Direction.WEST) == RedstoneSide.UP,
                    "normal dust steps down to 1/8 dust one tiny block below its floor (SIDE), the 1/8 dust climbs to it (UP) (" + dd + "; " + df + ")");
            check(power(df) == 15 && power(dd) == 14, "1/8 dust (15) powers the normal dust stepping down to it: 14 (" + power(df) + ", " + power(dd) + ")");
            Cell u = uDust(), p = dPower();
            w.remove(u.k(), u.x(), u.y(), u.z());
            w.remove(p.k(), p.x(), p.y(), p.z());
        } else if (tick == GONE) {
            BlockState ud = world.getBlockState(U_DUST), dd = world.getBlockState(D_DUST), df = state(w, dDust());
            check(ud.is(Blocks.REDSTONE_WIRE) && side(ud, Direction.EAST) != RedstoneSide.UP,
                    "the normal dust stops climbing when the 1/8 dust on the block goes (" + ud + ")");
            check(power(dd) == 0 && power(df) == 0, "the step-down pair goes dark when the 1/8 redstone block goes (normal " + power(dd)
                    + ", 1/8 " + power(df) + ")");
        } else if (tick == END) {
            SelfTest.noViolations(w, AREA, "the R8 redstone area is a valid tree");
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
