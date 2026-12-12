package gulliverblocks.debug;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Round 12, a source's reach counts in its own scale (play-test 8, the owner's decision; docs/status/R12-redstone.md,
 * D427–D433; part index 34). A 1/8 source powers a coarser consumer only when it, or the 1/8 block it strongly powers,
 * touches the consumer's face: a 1/8 lever on a normal stone's far side no longer opens the normal door beside the stone;
 * the same lever on the stone's edge by the door, or on the floor right beside the door, does. Every kind of source that
 * strongly powers a block (lever, button, plate, dust on and dust into a block, lightning rod, sculk sensor, torch,
 * repeater, comparator, observer) is checked on the far side and on the edge of a normal stone beside a normal lamp; every
 * kind of consumer reading the stone (dust of both evaluators, piston, quasi-connected piston, repeater, comparator, wall
 * torch) on both sides; 1/8 lamps reading the stone see only the 1/8 block the 1/8 lever powers; a normal lever still
 * powers its whole normal stone for 1/8 things on any face (unchanged); and a normal lever on a 2x stone powers only its
 * normal block of it (the same rule one scale up).
 */
public final class SelfTestR12Redstone implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(34), OY = 104, OZ = SelfTestPart.origin(34);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 34, OY + 5, OZ + 46);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState RB = Blocks.REDSTONE_BLOCK.defaultBlockState(), WIRE = Blocks.REDSTONE_WIRE.defaultBlockState();

    // A: 1/8 floor levers and normal doors (door one block east of each): far side of the stone, edge by the door,
    // on the floor right beside the door, on the floor four 1/8 blocks from the door
    private static final BlockPos A1_STONE = new BlockPos(OX + 2, OY, OZ), A2_STONE = new BlockPos(OX + 2, OY, OZ + 4);
    private static final BlockPos A3_CELL = new BlockPos(OX + 2, OY, OZ + 8), A4_CELL = new BlockPos(OX + 2, OY, OZ + 12);
    // R: a 1/8 lever on a normal stone's edge, 1/8 lamps in the split cell east of it; a normal lever on a normal stone,
    // 1/8 lamps east of it and a 1/8 door south of it
    private static final BlockPos R1_STONE = new BlockPos(OX + 8, OY, OZ), R2_STONE = new BlockPos(OX + 8, OY, OZ + 4);
    // M: one source kind per row, far side (x FAR) and edge (x EDGE) of a normal stone, a normal lamp east of the stone
    private static final int FAR_X = OX + 12, EDGE_X = OX + 16;
    // C: one consumer kind per row east of a normal stone, a 1/8 floor lever on the stone's far side / edge
    private static final int CFAR_X = OX + 20, CEDGE_X = OX + 24;
    // X: a 2x stone (world x X_X..X_X+1), a normal door east of it, a normal lever on its far / edge column
    private static final int X_X = OX + 28, XFAR_Z = OZ, XEDGE_Z = OZ + 6;

    private enum Src { LEVER, BUTTON, PLATE, DUST_ON, ROD, SENSOR, TORCH, REPEATER, COMPARATOR, OBSERVER, DUST_INTO }

    private enum Use { DUST, PISTON, REPEATER, COMPARATOR, TORCH, QC_PISTON }

    private static final int BUILD = 2, FINE = 3, POWER = 8, BUD = POWER + 1, CHECK = POWER + 5, OBS_END = POWER + 8, OFF = POWER + 10,
            END = POWER + 14, USE_DEADLINE = POWER + 200;
    /** The tick the consumers' own scheduled ticks had all run (C's checks), -1 before (D460). */
    private int usesChecked = -1;
    private boolean ended;
    private final boolean[] obsActive = new boolean[2], obsLit = new boolean[2];
    private final int[] obsSignal = new int[2];

    @Override
    public String name() {
        return "R12 redstone";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R12 redstone: " + what);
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

    private static boolean lit(BlockState st) {
        return st.is(Blocks.REDSTONE_LAMP) && st.getValue(BlockStateProperties.LIT);
    }

    private static int power(BlockState st) {
        return st.getBlock() instanceof RedstoneWireBlock ? st.getValue(RedstoneWireBlock.POWER) : -1;
    }

    /** Whether a source is on: powered, lit or carrying power. */
    private static boolean active(BlockState st) {
        if (st.hasProperty(BlockStateProperties.POWERED)) return st.getValue(BlockStateProperties.POWERED);
        if (st.hasProperty(BlockStateProperties.LIT)) return st.getValue(BlockStateProperties.LIT);
        return st.hasProperty(BlockStateProperties.POWER) && st.getValue(BlockStateProperties.POWER) > 0;
    }

    private static BlockState door(DoubleBlockHalf half) {
        return Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.HALF, half);
    }

    private static void door(ServerLevel world, BlockPos lower) {
        world.setBlock(lower, door(DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
        world.setBlock(lower.above(), door(DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
    }

    private static boolean open(ServerLevel world, BlockPos lower) {
        BlockState a = world.getBlockState(lower), b = world.getBlockState(lower.above());
        return a.is(Blocks.OAK_DOOR) && a.getValue(DoorBlock.OPEN) && b.is(Blocks.OAK_DOOR) && b.getValue(DoorBlock.OPEN);
    }

    private static boolean shut(ServerLevel world, BlockPos lower) {
        BlockState a = world.getBlockState(lower), b = world.getBlockState(lower.above());
        return a.is(Blocks.OAK_DOOR) && !a.getValue(DoorBlock.OPEN) && b.is(Blocks.OAK_DOOR) && !b.getValue(DoorBlock.OPEN);
    }

    private static BlockState floorLever() {
        return Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR);
    }

    private static void pull(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        if (a != null && a.state().is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(a.state(), a.level(), a.pos(), null);
    }

    private static void pull(ServerLevel level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.is(Blocks.LEVER)) ((LeverBlock) Blocks.LEVER).pull(st, level, pos, null);
    }

    /** A source set to {@code powered} the way the block itself does it: its state, then the neighbours of it and of the block it powers. */
    private static void powerUp(LatticeWorld w, Cell c, BlockState powered) {
        LatticeWorld.At a = w.at(c);
        if (a == null) return;
        a.level().setBlock(a.pos(), powered, Block.UPDATE_ALL);
        a.level().updateNeighborsAt(a.pos(), powered.getBlock());
        a.level().updateNeighborsAt(a.pos().below(), powered.getBlock());
    }

    // ------------------------------------------------------------------ the source matrix (M)

    private static BlockPos stone(Src s, boolean edge) {
        return new BlockPos(edge ? EDGE_X : FAR_X, s == Src.TORCH ? OY + 1 : OY, OZ + 4 * s.ordinal());
    }

    private static int col(boolean edge) {
        return edge ? 7 : 0;
    }

    /** The 1/8 cell (c, 0, z) on the stone's top, (c, 0, z) in the cell north of it, (c, y, 3) in the cell under it. */
    private static Cell top(BlockPos stone, int c, int z) {
        return fine(stone.above(), c, 0, z);
    }

    private static Cell north(BlockPos stone, int c, int z) {
        return fine(stone.north(), c, 0, z);
    }

    private static Cell under(BlockPos stone, int c, int y) {
        return fine(stone.below(), c, y, 3);
    }

    /** The source itself. */
    private static Cell source(Src s, boolean edge) {
        BlockPos st = stone(s, edge);
        int c = col(edge);
        return switch (s) {
            case LEVER, BUTTON, PLATE, DUST_ON, ROD, SENSOR -> top(st, c, 3);
            case TORCH -> under(st, c, 7);
            case REPEATER, COMPARATOR, OBSERVER, DUST_INTO -> north(st, c, 7);
        };
    }

    private static boolean placeSource(LatticeWorld w, Src s, boolean edge) {
        BlockPos st = stone(s, edge);
        int c = col(edge);
        Cell at = source(s, edge);
        return switch (s) {
            case LEVER -> put(w, at, floorLever());
            case BUTTON -> put(w, at, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR));
            case PLATE -> put(w, at, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
            case DUST_ON -> wire(w, top(st, c, 2)) && wire(w, at);
            case ROD -> put(w, at, Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState());
            case SENSOR -> put(w, at, Blocks.SCULK_SENSOR.defaultBlockState());
            case TORCH -> put(w, under(st, c, 6), STONE);
            case REPEATER -> put(w, at, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.NORTH));
            case COMPARATOR -> put(w, at, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH));
            case OBSERVER -> put(w, at, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.NORTH));
            case DUST_INTO -> wire(w, north(st, c, 6)) && wire(w, at);
        };
    }

    private static void powerSource(LatticeWorld w, Src s, boolean edge) {
        BlockPos st = stone(s, edge);
        int c = col(edge);
        Cell at = source(s, edge);
        LatticeWorld.At a = w.at(at);
        switch (s) {
            case LEVER -> pull(w, at);
            case BUTTON -> {
                if (a != null && a.state().is(Blocks.STONE_BUTTON)) ((ButtonBlock) Blocks.STONE_BUTTON).press(a.state(), a.level(), a.pos(), null);
            }
            case PLATE -> {
                if (a != null && a.state().is(Blocks.STONE_PRESSURE_PLATE)) powerUp(w, at, a.state().setValue(BlockStateProperties.POWERED, true));
            }
            case DUST_ON -> put(w, top(st, c, 1), RB);
            case ROD -> {
                if (a != null && a.state().getBlock() instanceof LightningRodBlock rod) rod.onLightningStrike(a.state(), a.level(), a.pos());
            }
            case SENSOR -> {
                if (a != null && a.state().is(Blocks.SCULK_SENSOR)) powerUp(w, at, a.state().setValue(BlockStateProperties.POWER, 15));
            }
            case TORCH -> put(w, at, Blocks.REDSTONE_TORCH.defaultBlockState());
            case REPEATER, COMPARATOR -> put(w, north(st, c, 6), RB);
            case OBSERVER -> put(w, north(st, c, 6), STONE);
            case DUST_INTO -> put(w, north(st, c, 5), RB);
        }
    }

    private static String kind(Src s) {
        return switch (s) {
            case LEVER -> "lever on top of";
            case BUTTON -> "button on top of";
            case PLATE -> "pressure plate on top of";
            case DUST_ON -> "dust line on top of";
            case ROD -> "struck lightning rod on top of";
            case SENSOR -> "sculk sensor on top of";
            case TORCH -> "redstone torch under";
            case REPEATER -> "repeater pointing into";
            case COMPARATOR -> "comparator pointing into";
            case OBSERVER -> "observer pulsing into";
            case DUST_INTO -> "dust line ending on";
        };
    }

    // ------------------------------------------------------------------ the consumers (C)

    private static BlockPos cStone(Use u, boolean edge) {
        return new BlockPos(edge ? CEDGE_X : CFAR_X, u == Use.QC_PISTON ? OY + 1 : OY, OZ + 4 * u.ordinal());
    }

    /** The consumer: east of the stone; the quasi-connected piston below that (diagonal to the stone). */
    private static BlockPos consumer(Use u, boolean edge) {
        BlockPos s = cStone(u, edge);
        return u == Use.QC_PISTON ? s.east().below() : s.east();
    }

    private static Cell cLever(Use u, boolean edge) {
        return top(cStone(u, edge), col(edge), 3);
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
            for (BlockPos s : new BlockPos[]{A1_STONE, A2_STONE, R1_STONE, R2_STONE}) world.setBlock(s, STONE, Block.UPDATE_ALL);
            for (BlockPos d : new BlockPos[]{A1_STONE.east(), A2_STONE.east(), A3_CELL.east(), A4_CELL.east()}) door(world, d);
            world.setBlock(R2_STONE.above(), floorLever(), Block.UPDATE_ALL);
            for (boolean edge : new boolean[]{false, true}) {
                for (Src s : Src.values()) {
                    world.setBlock(stone(s, edge), STONE, Block.UPDATE_ALL);
                    world.setBlock(stone(s, edge).east(), Blocks.REDSTONE_LAMP.defaultBlockState(), Block.UPDATE_ALL);
                }
                for (Use u : Use.values()) {
                    world.setBlock(cStone(u, edge), STONE, Block.UPDATE_ALL);
                    BlockPos at = consumer(u, edge);
                    switch (u) {
                        case DUST -> wire(world, at);
                        case PISTON -> world.setBlock(at, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
                        case REPEATER -> world.setBlock(at, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
                        case COMPARATOR -> world.setBlock(at, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
                        case TORCH -> world.setBlock(at, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
                        case QC_PISTON -> world.setBlock(at, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
                    }
                }
                door(world, new BlockPos(X_X + 2, OY, edge ? XEDGE_Z : XFAR_Z));
            }
        } else if (tick == FINE) {
            boolean ok = put(w, top(A1_STONE, 0, 3), floorLever());
            ok &= put(w, top(A2_STONE, 7, 3), floorLever());
            ok &= put(w, fine(A3_CELL, 7, 0, 3), floorLever());
            ok &= put(w, fine(A4_CELL, 3, 0, 3), floorLever());
            ok &= put(w, top(R1_STONE, 7, 3), floorLever());
            for (Cell c : new Cell[]{fine(R1_STONE.east(), 0, 7, 3), fine(R1_STONE.east(), 0, 0, 3), fine(R1_STONE.east(), 0, 7, 5),
                    fine(R2_STONE.east(), 0, 0, 3), fine(R2_STONE.east(), 0, 7, 5)}) ok &= put(w, c, Blocks.REDSTONE_LAMP.defaultBlockState());
            ok &= put(w, fine(R2_STONE.south(), 3, 0, 0), door(DoubleBlockHalf.LOWER));
            ok &= put(w, fine(R2_STONE.south(), 3, 1, 0), door(DoubleBlockHalf.UPPER));
            for (boolean edge : new boolean[]{false, true}) {
                for (Src s : Src.values()) ok &= placeSource(w, s, edge);
                for (Use u : Use.values()) ok &= put(w, cLever(u, edge), floorLever());
                int z = edge ? XEDGE_Z : XFAR_Z;
                ok &= w.place(1, X_X >> 1, OY >> 1, z >> 1, STONE, true) == null;
                world.setBlock(new BlockPos(edge ? X_X + 1 : X_X, OY + 2, z), floorLever(), Block.UPDATE_ALL);
            }
            check(ok, "place the 1/8 levers, sources, lamps and doors, the 2x stones and their normal levers");
        } else if (tick == POWER) {
            // A: the owner's cases, at once
            pull(w, top(A1_STONE, 0, 3));
            pull(w, top(A2_STONE, 7, 3));
            pull(w, fine(A3_CELL, 7, 0, 3));
            pull(w, fine(A4_CELL, 3, 0, 3));
            BlockState far = state(w, top(A1_STONE, 0, 3));
            int sig = world.getSignal(A1_STONE, Direction.WEST);
            check(active(far) && shut(world, A1_STONE.east()) && sig == 0, "a 1/8 lever on a normal stone's far side from the normal door "
                    + "doesn't open it: the 1/8 block it powers is 7 of its blocks from the door (" + far + ", stone's power toward the door " + sig
                    + ", " + world.getBlockState(A1_STONE.east()) + ")");
            int sig2 = world.getSignal(A2_STONE, Direction.WEST);
            check(open(world, A2_STONE.east()) && sig2 == 15, "the same lever on the stone's edge by the door opens it at once: the 1/8 block "
                    + "it powers touches the door (stone's power toward the door " + sig2 + ", " + world.getBlockState(A2_STONE.east()) + ")");
            check(open(world, A3_CELL.east()), "a 1/8 lever on the floor right beside a normal door opens it at once ("
                    + world.getBlockState(A3_CELL.east()) + ")");
            BlockState away = state(w, fine(A4_CELL, 3, 0, 3));
            check(active(away) && shut(world, A4_CELL.east()), "a 1/8 lever on the floor four 1/8 blocks from a normal door doesn't open it ("
                    + away + ", " + world.getBlockState(A4_CELL.east()) + ")");
            // R and C: the levers; X: the normal levers on the 2x stones
            pull(w, top(R1_STONE, 7, 3));
            pull(world, R2_STONE.above());
            for (boolean edge : new boolean[]{false, true}) {
                for (Use u : Use.values()) pull(w, cLever(u, edge));
                for (Src s : Src.values()) powerSource(w, s, edge);
                int z = edge ? XEDGE_Z : XFAR_Z;
                pull(world, new BlockPos(edge ? X_X + 1 : X_X, OY + 2, z));
            }
            BlockPos xFar = new BlockPos(X_X + 2, OY, XFAR_Z), xEdge = new BlockPos(X_X + 2, OY, XEDGE_Z);
            check(shut(world, xFar) && open(world, xEdge), "a normal lever on a 2x stone opens the normal door beside it only from the stone's "
                    + "edge by the door, not from its far column: its reach is one normal block (far " + world.getBlockState(xFar) + ", edge "
                    + world.getBlockState(xEdge) + ")");
        } else if (tick > POWER && tick <= OBS_END) {
            // a block update beside the quasi-connected pistons (nothing beside them changes when the levers are pulled)
            if (tick == BUD) for (boolean edge : new boolean[]{false, true}) world.neighborChanged(consumer(Use.QC_PISTON, edge), Blocks.STONE, null);
            for (boolean edge : new boolean[]{false, true}) {
                int i = edge ? 1 : 0;
                BlockPos st = stone(Src.OBSERVER, edge);
                obsActive[i] |= active(state(w, source(Src.OBSERVER, edge)));
                obsLit[i] |= lit(world.getBlockState(st.east()));
                obsSignal[i] = Math.max(obsSignal[i], world.getSignal(st, Direction.WEST));
            }
            if (tick == CHECK) checks(world, w);
            if (tick >= CHECK) consumers(world, w, tick);
            if (tick == OBS_END) {
                check(obsActive[0] && !obsLit[0] && obsSignal[0] == 0, "a 1/8 observer pulsing into a normal stone's far side doesn't "
                        + "light the normal lamp beside the stone (pulsed " + obsActive[0] + ", lit " + obsLit[0] + ", power " + obsSignal[0] + ")");
                check(obsActive[1] && obsLit[1] && obsSignal[1] > 0, "a 1/8 observer pulsing into the stone's edge by the lamp lights it "
                        + "(pulsed " + obsActive[1] + ", lit " + obsLit[1] + ", power " + obsSignal[1] + ")");
            }
        } else if (tick > OBS_END && usesChecked < 0) {
            consumers(world, w, tick);
        }
        if (tick == OFF) {
            pull(w, top(A2_STONE, 7, 3));
            check(shut(world, A2_STONE.east()), "the door closes at once when the 1/8 lever by it is pulled back (" + world.getBlockState(A2_STONE.east()) + ")");
            BlockPos lever = new BlockPos(X_X + 1, OY + 2, XEDGE_Z);
            pull(world, lever);
            check(shut(world, new BlockPos(X_X + 2, OY, XEDGE_Z)), "the door by the 2x stone closes at once when the normal lever is pulled back ("
                    + world.getBlockState(new BlockPos(X_X + 2, OY, XEDGE_Z)) + ")");
        } else if (tick >= END && usesChecked >= 0 && !ended) {
            ended = true;
            SelfTest.noViolations(w, AREA, "the R12 redstone area is a valid tree");
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
        }
    }

    private void checks(ServerLevel world, LatticeWorld w) {
        // M: every source kind, far side and edge
        for (Src s : Src.values()) {
            if (s == Src.OBSERVER) continue;
            for (boolean edge : new boolean[]{false, true}) {
                BlockPos st = stone(s, edge);
                BlockState src = state(w, source(s, edge)), lamp = world.getBlockState(st.east());
                int sig = world.getSignal(st, Direction.WEST);
                if (edge) check(active(src) && lit(lamp) && sig > 0, "a 1/8 " + kind(s) + " a normal stone's edge by the normal lamp lights it ("
                        + src + ", stone's power toward the lamp " + sig + ")");
                else check(active(src) && !lit(lamp) && sig == 0, "a 1/8 " + kind(s) + " a normal stone's far side doesn't light the normal lamp "
                        + "beside the stone (" + src + ", stone's power toward the lamp " + sig + ")");
            }
        }
    }

    /** Whether a block of the world still has a scheduled tick pending (it has not switched yet). */
    private static boolean pending(ServerLevel world, BlockPos pos) {
        return world.getBlockTicks().hasScheduledTick(pos, world.getBlockState(pos).getBlock());
    }

    /**
     * C: every consumer kind reading the stone, once the repeaters', comparators' and torches' own scheduled ticks have
     * run. A freshly generated world queues hundreds of thousands of worldgen block ticks (leaves, sand, gravel) whose
     * chunks start ticking in the place phase's first ticks; vanilla runs at most 65536 block ticks a game tick, so a
     * normal-priority tick scheduled then can run several ticks late (D460). The checks wait for it (up to 200 ticks).
     */
    private void consumers(ServerLevel world, LatticeWorld w, int tick) {
        if (usesChecked >= 0) return;
        boolean waiting = false;
        for (boolean edge : new boolean[]{false, true})
            for (Use u : new Use[]{Use.REPEATER, Use.COMPARATOR, Use.TORCH}) waiting |= pending(world, consumer(u, edge));
        if (waiting && tick < USE_DEADLINE) return;
        usesChecked = tick;
        if (tick > CHECK) GulliverBlocks.LOGGER.info("R12 redstone: the consumers' scheduled ticks ran by tick {} (checks from tick {})", tick, CHECK);
        for (boolean edge : new boolean[]{false, true}) {
            String where = edge ? "on the stone's edge by it" : "on the stone's far side";
            BlockState lever = state(w, cLever(Use.DUST, edge));
            BlockPos dust = consumer(Use.DUST, edge);
            int p = power(world.getBlockState(dust));
            check(active(lever) && p == (edge ? 15 : 0), "normal dust beside a normal stone with a 1/8 lever " + where + ": power " + p);
            world.setBlock(dust, world.getBlockState(dust).setValue(RedstoneWireBlock.POWER, 7), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            //#if MC >= 1.21.2
            new net.minecraft.world.level.redstone.ExperimentalRedstoneWireEvaluator((RedstoneWireBlock) Blocks.REDSTONE_WIRE)
                    .updatePowerStrength(world, dust, world.getBlockState(dust), null, false);
            //#else
            //$$ // before 1.21.2 there is no experimental evaluator: the default wire's own update reads it (D452)
            //$$ world.getBlockState(dust).handleNeighborChanged(world, dust, Blocks.AIR, dust, false);
            //#endif
            int px = power(world.getBlockState(dust));
            check(px == (edge ? 15 : 0), "the experimental wire evaluator, run on that dust (set to 7), reads the same: power " + px);
            BlockState piston = world.getBlockState(consumer(Use.PISTON, edge));
            check(piston.is(Blocks.PISTON) && piston.getValue(PistonBaseBlock.EXTENDED) == edge, "a normal piston beside a normal stone with a 1/8 "
                    + "lever " + where + (edge ? " extends" : " stays in") + " (" + piston + ")");
            BlockState rep = world.getBlockState(consumer(Use.REPEATER, edge));
            check(rep.is(Blocks.REPEATER) && rep.getValue(RepeaterBlock.POWERED) == edge, "a normal repeater reading a normal stone with a 1/8 lever "
                    + where + (edge ? " turns on" : " stays off") + " (" + rep + ")");
            int out = world.getBlockEntity(consumer(Use.COMPARATOR, edge)) instanceof ComparatorBlockEntity c ? c.getOutputSignal() : -1;
            check(out == (edge ? 15 : 0), "a normal comparator reading a normal stone with a 1/8 lever " + where + ": output " + out);
            BlockState torch = world.getBlockState(consumer(Use.TORCH, edge));
            check(torch.is(Blocks.REDSTONE_WALL_TORCH) && torch.getValue(RedstoneWallTorchBlock.LIT) != edge, "a normal redstone torch on a normal "
                    + "stone's side with a 1/8 lever " + where + (edge ? " goes out" : " stays lit") + " (" + torch + ")");
            BlockState qc = world.getBlockState(consumer(Use.QC_PISTON, edge));
            check(qc.is(Blocks.PISTON) && qc.getValue(PistonBaseBlock.EXTENDED) == edge, "a quasi-connected normal piston (the stone beside the block "
                    + "above it) with a 1/8 lever " + where + (edge ? " extends" : " stays in") + " when told (" + qc + ")");
        }
        // R: 1/8 lamps reading a normal stone see only the 1/8 block a 1/8 lever powers; a normal lever powers its whole normal stone
        boolean l1 = lit(state(w, fine(R1_STONE.east(), 0, 7, 3))), l2 = lit(state(w, fine(R1_STONE.east(), 0, 0, 3)));
        boolean l3 = lit(state(w, fine(R1_STONE.east(), 0, 7, 5)));
        check(l1 && !l2 && !l3, "1/8 lamps on a normal stone's side with a 1/8 lever on its edge: only the one touching the 1/8 block the lever "
                + "powers lights (touching " + l1 + ", lower " + l2 + ", beside " + l3 + ")");
        boolean m1 = lit(state(w, fine(R2_STONE.east(), 0, 0, 3))), m2 = lit(state(w, fine(R2_STONE.east(), 0, 7, 5)));
        BlockState small = state(w, fine(R2_STONE.south(), 3, 0, 0));
        check(m1 && m2 && small.is(Blocks.OAK_DOOR) && small.getValue(DoorBlock.OPEN), "a normal lever powers its whole normal stone: 1/8 lamps on "
                + "the stone's side and a 1/8 door at its other side all switch (unchanged; " + m1 + ", " + m2 + ", " + small + ")");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
