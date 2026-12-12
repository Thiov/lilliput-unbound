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
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;

/**
 * Round 7, redstone across scales (docs/status/R7-redstone.md, D370–D374; part index 26). A 1/8 repeater
 * beside a powered normal repeater is locked, and a normal repeater beside a powered 1/8 repeater; both stay
 * off while locked with their input on and turn on once the lock goes. Comparators in subtract mode take a
 * redstone block of the other scale at their side as 15 (both ways) and 1/8 dust at a normal one's side as its power.
 * A 1/8 observer facing a normal block and a normal observer facing a split cell fire in the same tick as a
 * normal observer facing a normal block changed at the same moment. A quasi-connected (BUD-armed) 1/8 piston
 * on one face of a split cell stays put when a normal block appears at another face, and extends when one
 * appears at its own face.
 */
public final class SelfTestR7Redstone implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(26), OY = 104, OZ = SelfTestPart.origin(26);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 22, OY + 4, OZ + 12);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState RB = Blocks.REDSTONE_BLOCK.defaultBlockState();

    // R1: a 1/8 repeater (facing north) on the east face of S_R1, a normal repeater east of it pointing into it
    private static final BlockPos R1_CELL = new BlockPos(OX + 2, OY, OZ), R1_REP = R1_CELL.east(), R1_POWER = R1_REP.east();
    // R2: a normal repeater (facing north) east of S_R2, a 1/8 repeater on S_R2's east face pointing into it
    private static final BlockPos R2_CELL = new BlockPos(OX + 2, OY, OZ + 4), R2_REP = R2_CELL.east(), R2_INPUT = R2_REP.north();
    // K1: a normal comparator (subtract, facing south, input a normal redstone block) with S_K1 at its west side
    private static final BlockPos K1_CELL = new BlockPos(OX + 7, OY, OZ), K1_COMP = K1_CELL.east(), K1_INPUT = K1_COMP.south();
    // K2: a 1/8 comparator (subtract, facing south, input a 1/8 redstone block) on S_K2's east face, a normal redstone block at its east side
    private static final BlockPos K2_CELL = new BlockPos(OX + 7, OY, OZ + 4), K2_SIDE = K2_CELL.east();
    // K3: a normal comparator (subtract, facing south, input a normal redstone block) with 1/8 dust (14) on S_K3's east face at its west side
    private static final BlockPos K3_CELL = new BlockPos(OX + 7, OY, OZ + 8), K3_COMP = K3_CELL.east(), K3_INPUT = K3_COMP.south();
    // O: a 1/8 observer facing a normal block, a normal observer facing a split cell, a normal reference pair
    private static final BlockPos O1_CELL = new BlockPos(OX + 12, OY, OZ), O1_BLOCK = O1_CELL.east();
    private static final BlockPos O2_CELL = new BlockPos(OX + 12, OY, OZ + 4), O2_OBS = O2_CELL.east();
    private static final BlockPos O3_BLOCK = new BlockPos(OX + 12, OY, OZ + 8), O3_OBS = O3_BLOCK.east();
    // Q: a 1/8 piston (facing north) on S_Q's west face, a 1/8 redstone block two above it (quasi-connection)
    private static final BlockPos Q_CELL = new BlockPos(OX + 17, OY, OZ), Q_FAR = Q_CELL.east(), Q_NEAR = Q_CELL.west();

    private static final int BUILD = 2, FINE = 3, POWER = 8, SIDE = 12, LOCKED = 18, ARM = 20, INPUT_CHECK = 26,
            FAR = 30, NEAR = 36, OBS = 40, UNLOCKED = 44, EXTENDED = 46, OBS_END = 48, END = 56;
    private int k1Before = -1, k2Before = -1, k3Before = -1, firstRef = -1, firstFine = -1, firstCoarse = -1;

    @Override
    public String name() {
        return "R7 redstone";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R7 redstone: " + what);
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

    private static int output(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof ComparatorBlockEntity c ? c.getOutputSignal() : -1;
    }

    private static int output(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? -1 : output(a.level(), a.pos());
    }

    private static BlockState repeater(Direction facing) {
        return Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, facing);
    }

    private static BlockState subtract(Direction facing) {
        return Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, facing).setValue(ComparatorBlock.MODE, ComparatorMode.SUBTRACT);
    }

    private static BlockState observer(Direction facing) {
        return Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, facing);
    }

    private static boolean is(BlockState st, net.minecraft.world.level.block.state.properties.BooleanProperty p, Block block) {
        return st.is(block) && st.getValue(p);
    }

    private static String rep(BlockState st) {
        return st.is(Blocks.REPEATER) ? "powered " + st.getValue(RepeaterBlock.POWERED) + " locked " + st.getValue(RepeaterBlock.LOCKED) : st.toString();
    }

    // the cells: R1's 1/8 repeater and its input, R2's 1/8 repeater and its power, K1's side, K2's comparator and input, K3's dust,
    // O1's observer, O2's changing 1/8 block, Q's piston and its quasi-connection
    private static Cell r1Rep() { return fine(R1_CELL, 7, 0, 3); }
    private static Cell r1Input() { return fine(R1_CELL, 7, 0, 2); }
    private static Cell r2Rep() { return fine(R2_CELL, 7, 0, 3); }
    private static Cell r2Power() { return fine(R2_CELL, 6, 0, 3); }
    private static Cell k1Side() { return fine(K1_CELL, 7, 0, 3); }
    private static Cell k2Comp() { return fine(K2_CELL, 7, 0, 3); }
    private static Cell k2Input() { return fine(K2_CELL, 7, 0, 4); }
    private static Cell k3Dust() { return fine(K3_CELL, 7, 0, 3); }
    private static Cell o1Obs() { return fine(O1_CELL, 7, 0, 3); }
    private static Cell o2Face() { return fine(O2_CELL, 7, 0, 3); }
    private static Cell qPiston() { return fine(Q_CELL, 0, 0, 4); }
    private static Cell qArm() { return fine(Q_CELL, 0, 2, 4); }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        } else if (tick == BUILD) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = AREA.minX(); x < AREA.maxX(); x++)
                for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                    for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            world.setBlock(R1_REP, repeater(Direction.EAST), Block.UPDATE_ALL);
            world.setBlock(R2_REP, repeater(Direction.NORTH), Block.UPDATE_ALL);
            world.setBlock(K1_COMP, subtract(Direction.SOUTH), Block.UPDATE_ALL);
            world.setBlock(K1_INPUT, RB, Block.UPDATE_ALL);
            world.setBlock(K3_COMP, subtract(Direction.SOUTH), Block.UPDATE_ALL);
            world.setBlock(K3_INPUT, RB, Block.UPDATE_ALL);
            world.setBlock(O1_BLOCK, STONE, Block.UPDATE_ALL);
            world.setBlock(O2_OBS, observer(Direction.WEST), Block.UPDATE_ALL);
            world.setBlock(O3_BLOCK, STONE, Block.UPDATE_ALL);
            world.setBlock(O3_OBS, observer(Direction.WEST), Block.UPDATE_ALL);
        } else if (tick == FINE) {
            boolean ok = put(w, r1Rep(), repeater(Direction.NORTH));
            ok &= put(w, r2Rep(), repeater(Direction.WEST));
            ok &= put(w, fine(K1_CELL, 0, 0, 0), STONE);
            ok &= put(w, k2Comp(), subtract(Direction.SOUTH));
            ok &= put(w, k2Input(), RB);
            ok &= put(w, fine(K3_CELL, 6, 0, 3), Blocks.REDSTONE_WIRE.defaultBlockState());
            ok &= put(w, k3Dust(), Blocks.REDSTONE_WIRE.defaultBlockState());
            ok &= put(w, o1Obs(), observer(Direction.EAST));
            ok &= put(w, fine(O2_CELL, 0, 0, 0), STONE);
            ok &= put(w, qPiston(), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.NORTH));
            check(ok, "place the 1/8 repeaters, comparator, observer, piston and stones");
        } else if (tick == POWER) {
            world.setBlock(R1_POWER, RB, Block.UPDATE_ALL);
            check(put(w, r2Power(), RB), "power the 1/8 repeater beside the normal one");
        } else if (tick == BUILD + 3) {
            // PORT1211-DEBUG (temporary)
            gulliverblocks.GulliverBlocks.LOGGER.info("PORT1211 K1 at {}: out {} ticked {} pending {}", world.getGameTime(), output(world, K1_COMP),
                    world.getBlockTicks().hasScheduledTick(K1_COMP, Blocks.COMPARATOR), world.getBlockTicks().count());
            java.util.Map<String, Integer> byType = new java.util.HashMap<>();
            java.util.Map<String, Integer> byChunk = new java.util.HashMap<>();
            for (long c : world.getForcedChunks()) {
                net.minecraft.world.level.chunk.LevelChunk ch = world.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(c),
                        net.minecraft.world.level.ChunkPos.getZ(c));
                if (ch == null || !(ch.getBlockTicks() instanceof net.minecraft.world.ticks.LevelChunkTicks<?> t)) continue;
                t.getAll().forEach(st -> {
                    byType.merge(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey((Block) st.type())), 1, Integer::sum);
                    byChunk.merge(new net.minecraft.world.level.ChunkPos(c) + " t" + st.triggerTick(), 1, Integer::sum);
                });
            }
            gulliverblocks.GulliverBlocks.LOGGER.info("PORT1211 pending by type {}", byType.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(10).toList());
            gulliverblocks.GulliverBlocks.LOGGER.info("PORT1211 pending by chunk/time {}", byChunk.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(10).toList());
        } else if (tick == SIDE) {
            // PORT1211-DEBUG (temporary)
            gulliverblocks.GulliverBlocks.LOGGER.info("PORT1211 K1 cell {} ctrlW {} ctrlE {} side {} input {} comp {} out {} ticked {} K3 cell {} ctrlW {} side {} out {}",
                    world.getBlockState(K1_CELL), world.getControlInputSignal(K1_CELL, Direction.WEST, false),
                    world.getControlInputSignal(K1_COMP.east(), Direction.EAST, false),
                    gulliverblocks.seam.SeamRedstone.sideInput(world, K1_COMP, Direction.SOUTH, false), world.getSignal(K1_INPUT, Direction.SOUTH),
                    world.getBlockState(K1_COMP), output(world, K1_COMP), world.getBlockTicks().hasScheduledTick(K1_COMP, Blocks.COMPARATOR),
                    world.getBlockState(K3_CELL) + " entities loaded " + world.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(K1_COMP))
                            + " block ticking " + world.shouldTickBlocksAt(net.minecraft.world.level.ChunkPos.asLong(K1_COMP))
                            + " entity ticking " + world.isPositionEntityTicking(K1_COMP) + " block ticks pending " + world.getBlockTicks().count()
                            + " time " + world.getGameTime(), world.getControlInputSignal(K3_CELL, Direction.WEST, false),
                    gulliverblocks.seam.SeamRedstone.sideInput(world, K3_COMP, Direction.SOUTH, false), output(world, K3_COMP));
            k1Before = output(world, K1_COMP);
            k2Before = output(w, k2Comp());
            k3Before = output(world, K3_COMP);
            boolean ok = put(w, k1Side(), RB);
            world.setBlock(K2_SIDE, RB, Block.UPDATE_ALL);
            ok &= put(w, fine(K3_CELL, 5, 0, 3), RB);
            check(ok, "place the redstone blocks at the comparators' sides and the 1/8 dust's");
        } else if (tick == LOCKED) {
            BlockState small = state(w, r1Rep()), big = world.getBlockState(R2_REP);
            check(is(small, RepeaterBlock.LOCKED, Blocks.REPEATER) && !small.getValue(RepeaterBlock.POWERED),
                    "a 1/8 repeater beside a powered normal repeater pointing into it is locked (" + rep(small) + ")");
            check(is(big, RepeaterBlock.LOCKED, Blocks.REPEATER) && !big.getValue(RepeaterBlock.POWERED),
                    "a normal repeater beside a powered 1/8 repeater pointing into it is locked (" + rep(big) + ")");
            int k1 = output(world, K1_COMP), k2 = output(w, k2Comp()), k3 = output(world, K3_COMP);
            check(k1Before == 15 && k1 == 0, "a normal comparator in subtract mode takes a 1/8 redstone block at its side as 15 (output "
                    + k1Before + " -> " + k1 + ")");
            check(k2Before == 15 && k2 == 0, "a 1/8 comparator in subtract mode takes a normal redstone block at its side as 15 (output "
                    + k2Before + " -> " + k2 + ")");
            BlockState dust = state(w, k3Dust());
            int power = dust.getBlock() instanceof net.minecraft.world.level.block.RedstoneWireBlock
                    ? dust.getValue(net.minecraft.world.level.block.RedstoneWireBlock.POWER) : -1;
            check(k3Before == 15 && power == 14 && k3 == 1, "a normal comparator in subtract mode takes 1/8 dust (14) at its side as its power (output "
                    + k3Before + " -> " + k3 + ", dust " + power + ")");
            boolean ok = put(w, r1Input(), RB);
            world.setBlock(R2_INPUT, RB, Block.UPDATE_ALL);
            check(ok, "power the locked repeaters' inputs");
        } else if (tick == ARM) {
            check(put(w, qArm(), RB), "place the 1/8 redstone block two above the 1/8 piston");
        } else if (tick == INPUT_CHECK) {
            BlockState small = state(w, r1Rep()), big = world.getBlockState(R2_REP);
            check(small.is(Blocks.REPEATER) && !small.getValue(RepeaterBlock.POWERED) && big.is(Blocks.REPEATER) && !big.getValue(RepeaterBlock.POWERED),
                    "locked repeaters across the seam stay off with their input on (1/8: " + rep(small) + "; normal: " + rep(big) + ")");
            // take the lockers' power away
            world.setBlock(R1_POWER, AIR, Block.UPDATE_ALL);
            Cell p = r2Power();
            w.remove(p.k(), p.x(), p.y(), p.z());
        } else if (tick == FAR) {
            BlockState piston = state(w, qPiston());
            check(piston.is(Blocks.PISTON) && !piston.getValue(PistonBaseBlock.EXTENDED),
                    "the quasi-connected 1/8 piston is armed, not fired by the redstone block two above it (" + piston + ")");
            world.setBlock(Q_FAR, STONE, Block.UPDATE_ALL);
        } else if (tick == NEAR) {
            BlockState piston = state(w, qPiston());
            check(piston.is(Blocks.PISTON) && !piston.getValue(PistonBaseBlock.EXTENDED),
                    "a quasi-connected 1/8 piston on one face of a split cell stays put when a normal block appears at another face (" + piston + ")");
            world.setBlock(Q_NEAR, STONE, Block.UPDATE_ALL);
        } else if (tick == OBS) {
            BlockState o1 = state(w, o1Obs()), o2 = world.getBlockState(O2_OBS), o3 = world.getBlockState(O3_OBS);
            check(o1.is(Blocks.OBSERVER) && !o1.getValue(ObserverBlock.POWERED) && !o2.getValue(ObserverBlock.POWERED) && !o3.getValue(ObserverBlock.POWERED),
                    "the observers are quiet before the change (" + o1 + ", " + o2 + ", " + o3 + ")");
            world.setBlock(O3_BLOCK, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(O1_BLOCK, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            check(put(w, o2Face(), STONE), "place a 1/8 stone on the face the normal observer watches");
        } else if (tick > OBS && tick <= OBS_END) {
            if (firstRef < 0 && is(world.getBlockState(O3_OBS), ObserverBlock.POWERED, Blocks.OBSERVER)) firstRef = tick;
            if (firstFine < 0 && is(state(w, o1Obs()), ObserverBlock.POWERED, Blocks.OBSERVER)) firstFine = tick;
            if (firstCoarse < 0 && is(world.getBlockState(O2_OBS), ObserverBlock.POWERED, Blocks.OBSERVER)) firstCoarse = tick;
            if (tick == UNLOCKED) {
                BlockState small = state(w, r1Rep()), big = world.getBlockState(R2_REP);
                check(is(small, RepeaterBlock.POWERED, Blocks.REPEATER) && !small.getValue(RepeaterBlock.LOCKED),
                        "the 1/8 repeater unlocks and turns on when the normal repeater beside it goes off (" + rep(small) + ")");
                check(is(big, RepeaterBlock.POWERED, Blocks.REPEATER) && !big.getValue(RepeaterBlock.LOCKED),
                        "the normal repeater unlocks and turns on when the 1/8 repeater beside it goes off (" + rep(big) + ")");
            }
            if (tick == EXTENDED) {
                BlockState piston = state(w, qPiston());
                check(piston.is(Blocks.PISTON) && piston.getValue(PistonBaseBlock.EXTENDED),
                        "the quasi-connected 1/8 piston extends when a normal block appears at its own face (" + piston + ")");
            }
            if (tick == OBS_END) {
                check(firstRef > OBS && firstFine == firstRef, "a 1/8 observer facing a normal block fires when the block changes, in the same tick as a "
                        + "normal observer (tick " + firstFine + ", normal " + firstRef + ")");
                check(firstRef > OBS && firstCoarse == firstRef, "a normal observer facing a split cell fires when the 1/8 block on that face changes, in the "
                        + "same tick as a normal observer (tick " + firstCoarse + ", normal " + firstRef + ")");
            }
        } else if (tick == END) {
            SelfTest.noViolations(w, AREA, "the R7 redstone area is a valid tree");
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
