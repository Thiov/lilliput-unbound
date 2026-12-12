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
 * or the source goes. A normal torch on a split cell pops in the same tick its 1/8 support goes; a normal observer
 * facing a split cell fires for a change deep inside it in the same tick as one facing a normal block. A normal
 * repeater removed in front of a split cell doesn't fire a quasi-connected 1/8 piston on another face. Power
 * through a split cell darkens what a removed lever powered while another lever on another face stays (D373), and
 * the experimental wire evaluator passes power through a split cell (D374, run directly: the flag is off).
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

    // M (D373): a split cell of 1/4 stone faces west and east, a 1/4 lamp behind each, a normal lever on each face
    private static final BlockPos M_CELL = new BlockPos(OX + 7, OY, OZ);
    // E (D374): a split cell with a 1/4 stone roof and a 1/4 lamp under it, normal dust on the roof
    private static final BlockPos E_CELL = new BlockPos(OX + 7, OY, OZ + 4), E_DUST = E_CELL.above();
    // T: a normal torch on a split cell's four central 1/8 stones; O: a normal observer facing a split cell, a normal reference
    private static final BlockPos T_CELL = new BlockPos(OX + 11, OY, OZ), T_TORCH = T_CELL.above();
    private static final BlockPos O_CELL = new BlockPos(OX + 11, OY, OZ + 4), O_OBS = O_CELL.east();
    private static final BlockPos O_REF = new BlockPos(OX + 11, OY, OZ + 8), O_REF_OBS = O_REF.east();
    // Q: a quasi-connected 1/8 piston on a split cell's west face, a normal repeater at its east face pointing into it
    private static final BlockPos Q_CELL = new BlockPos(OX + 2, OY, OZ + 8), Q_REP = Q_CELL.east();

    private static final int BUILD = 2, FINE = 3, ARM = 5, PULL = 6, CHECK = 10, GONE = 16, EXTENDED = 22, OBS = 30, OBS_END = 38, END = 40;
    private int firstRef = -1, firstDeep = -1;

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

    private static Cell quarter(BlockPos world, int dx, int dy, int dz) {
        return new Cell(-2, (world.getX() << 2) + dx, (world.getY() << 2) + dy, (world.getZ() << 2) + dz);
    }

    private static boolean lit(BlockState st) {
        return st.is(Blocks.REDSTONE_LAMP) && st.getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT);
    }

    private static boolean powered(ServerLevel level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return st.is(Blocks.OBSERVER) && st.getValue(net.minecraft.world.level.block.ObserverBlock.POWERED);
    }

    private static BlockState lever(Direction facing) {
        return Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                .setValue(net.minecraft.world.level.block.LeverBlock.FACING, facing);
    }

    private static void pull(ServerLevel level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.is(Blocks.LEVER)) ((net.minecraft.world.level.block.LeverBlock) Blocks.LEVER).pull(st, level, pos, null);
    }

    private static Cell mWestLamp() { return quarter(M_CELL, 1, 1, 1); }
    private static Cell mEastLamp() { return quarter(M_CELL, 2, 2, 2); }
    private static Cell eLamp() { return quarter(E_CELL, 1, 2, 1); }
    private static Cell qPiston() { return fine(Q_CELL, 0, 0, 4); }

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
            world.setBlock(O_OBS, Blocks.OBSERVER.defaultBlockState().setValue(net.minecraft.world.level.block.ObserverBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
            world.setBlock(O_REF, STONE, Block.UPDATE_ALL);
            world.setBlock(O_REF_OBS, Blocks.OBSERVER.defaultBlockState().setValue(net.minecraft.world.level.block.ObserverBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        } else if (tick == FINE) {
            boolean ok = wire(w, uDust());
            ok &= put(w, fine(D_CELL, 0, 6, 3), STONE);
            ok &= put(w, dPower(), RB);
            ok &= wire(w, dDust());
            for (int a = 0; a < 4; a++)
                for (int b = 0; b < 4; b++) {
                    ok &= put(w, quarter(M_CELL, 0, a, b), STONE);
                    ok &= put(w, quarter(M_CELL, 3, a, b), STONE);
                    ok &= put(w, quarter(E_CELL, a, 3, b), STONE);
                }
            ok &= put(w, mWestLamp(), Blocks.REDSTONE_LAMP.defaultBlockState());
            ok &= put(w, mEastLamp(), Blocks.REDSTONE_LAMP.defaultBlockState());
            ok &= put(w, eLamp(), Blocks.REDSTONE_LAMP.defaultBlockState());
            for (int a = 3; a <= 4; a++) for (int b = 3; b <= 4; b++) ok &= put(w, fine(T_CELL, a, 7, b), STONE);
            ok &= put(w, fine(O_CELL, 0, 0, 0), STONE);
            ok &= put(w, qPiston(), Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, Direction.NORTH));
            check(ok, "place the 1/8 and 1/4 dust, stones, lamps, redstone block and piston");
        } else if (tick == ARM) {
            check(put(w, fine(Q_CELL, 0, 2, 4), RB), "place the 1/8 redstone block two above the 1/8 piston");
            world.setBlock(M_CELL.west(), lever(Direction.WEST), Block.UPDATE_ALL);
            world.setBlock(M_CELL.east(), lever(Direction.EAST), Block.UPDATE_ALL);
            wire(world, E_DUST);
            world.setBlock(T_TORCH, Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);
        } else if (tick == PULL) {
            world.setBlock(Q_REP, Blocks.REPEATER.defaultBlockState().setValue(net.minecraft.world.level.block.RepeaterBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
            pull(world, M_CELL.west());
            pull(world, M_CELL.east());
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
            // D373: both levers light their lamps; the west one goes
            check(lit(state(w, mWestLamp())) && lit(state(w, mEastLamp())), "normal levers on two faces of a split cell light the 1/4 lamps behind "
                    + "the 1/4 stones they power (" + state(w, mWestLamp()) + ", " + state(w, mEastLamp()) + ")");
            world.setBlock(M_CELL.west(), AIR, Block.UPDATE_ALL);
            //#if MC >= 1.21.2
            // D374: the experimental evaluator, run directly (the redstone experiments flag is off in the test world)
            world.setBlock(E_DUST.east(), RB, Block.UPDATE_CLIENTS);
            boolean dark = !lit(state(w, eLamp())) && power(world.getBlockState(E_DUST)) == 0;
            new net.minecraft.world.level.redstone.ExperimentalRedstoneWireEvaluator((RedstoneWireBlock) Blocks.REDSTONE_WIRE)
                    .updatePowerStrength(world, E_DUST, world.getBlockState(E_DUST), null, false);
            check(dark && power(world.getBlockState(E_DUST)) == 15 && lit(state(w, eLamp())), "the experimental wire evaluator powering normal dust on a "
                    + "split cell's 1/4 stone roof lights the 1/4 lamp under the roof at once (dark before " + dark + ", " + state(w, eLamp()) + ")");
            //#else
            //$$ // D374 before 1.21.2 (no experimental evaluator, D452): the default wire's own update, run directly
            //$$ world.setBlock(E_DUST.east(), RB, Block.UPDATE_CLIENTS);
            //$$ boolean dark = !lit(state(w, eLamp())) && power(world.getBlockState(E_DUST)) == 0;
            //$$ world.getBlockState(E_DUST).handleNeighborChanged(world, E_DUST, Blocks.REDSTONE_BLOCK, E_DUST.east(), false);
            //$$ check(dark && power(world.getBlockState(E_DUST)) == 15 && lit(state(w, eLamp())), "the wire's own update powering normal dust on a "
            //$$         + "split cell's 1/4 stone roof lights the 1/4 lamp under the roof at once (dark before " + dark + ", " + state(w, eLamp()) + ")");
            //#endif
            // support fine -> coarse: the torch pops in the same tick
            boolean torch = world.getBlockState(T_TORCH).is(Blocks.TORCH);
            Cell t = fine(T_CELL, 3, 7, 3);
            w.remove(t.k(), t.x(), t.y(), t.z());
            check(torch && world.getBlockState(T_TORCH).isAir(), "a normal torch on a split cell pops in the same tick one of its four central 1/8 "
                    + "stones goes (before " + torch + ", now " + world.getBlockState(T_TORCH) + ")");
            // D383: the repeater in front of the split cell goes
            BlockState piston = state(w, qPiston());
            check(piston.is(Blocks.PISTON) && !piston.getValue(net.minecraft.world.level.block.piston.PistonBaseBlock.EXTENDED),
                    "the quasi-connected 1/8 piston stays put when a normal repeater is placed in front of the split cell (" + piston + ")");
            world.setBlock(Q_REP, AIR, Block.UPDATE_ALL);
        } else if (tick == GONE) {
            BlockState ud = world.getBlockState(U_DUST), dd = world.getBlockState(D_DUST), df = state(w, dDust());
            check(ud.is(Blocks.REDSTONE_WIRE) && side(ud, Direction.EAST) != RedstoneSide.UP,
                    "the normal dust stops climbing when the 1/8 dust on the block goes (" + ud + ")");
            check(power(dd) == 0 && power(df) == 0, "the step-down pair goes dark when the 1/8 redstone block goes (normal " + power(dd)
                    + ", 1/8 " + power(df) + ")");
            check(!lit(state(w, mWestLamp())) && lit(state(w, mEastLamp())), "removing the lever on one face of a split cell darkens the 1/4 lamp it "
                    + "powered, the other lever's lamp stays lit (" + state(w, mWestLamp()) + ", " + state(w, mEastLamp()) + ")");
            BlockState piston = state(w, qPiston());
            check(piston.is(Blocks.PISTON) && !piston.getValue(net.minecraft.world.level.block.piston.PistonBaseBlock.EXTENDED),
                    "a normal repeater removed in front of one face of a split cell doesn't fire a quasi-connected 1/8 piston on another face (" + piston + ")");
            world.setBlock(Q_CELL.west(), STONE, Block.UPDATE_ALL);
        } else if (tick == EXTENDED) {
            BlockState piston = state(w, qPiston());
            check(piston.is(Blocks.PISTON) && piston.getValue(net.minecraft.world.level.block.piston.PistonBaseBlock.EXTENDED),
                    "the quasi-connected 1/8 piston extends when a normal block appears at its own face (" + piston + ")");
        } else if (tick == OBS) {
            check(!powered(world, O_OBS) && !powered(world, O_REF_OBS), "the observers are quiet before the change");
            world.setBlock(O_REF, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            check(put(w, fine(O_CELL, 3, 3, 3), STONE), "place a 1/8 stone deep inside the split cell the normal observer faces");
        } else if (tick > OBS && tick <= OBS_END) {
            if (firstRef < 0 && powered(world, O_REF_OBS)) firstRef = tick;
            if (firstDeep < 0 && powered(world, O_OBS)) firstDeep = tick;
            if (tick == OBS_END) check(firstRef > OBS && firstDeep == firstRef, "a normal observer facing a split cell fires for a change deep inside it "
                    + "in the same tick as a normal observer (tick " + firstDeep + ", normal " + firstRef + ")");
        } else if (tick == END) {
            SelfTest.noViolations(w, AREA, "the R8 redstone area is a valid tree");
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
