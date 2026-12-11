package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Round 9, the owner's play-test 7 findings (part index 32). Pressure plates across scales (D403): a normal pig on a
 * 1/8 stone plate presses it and the plate comes up again when it leaves; a 1/16 pig presses it too, a 1/64 pig is too
 * light for it (Gulliver's tiny size, relative to the plate). Melee reach in the mob's size (D404): a 1/8 zombie
 * doesn't reach a pig half a block past its box, a normal one does; an 8x zombie reaches two blocks past its box. A 1/8
 * arrow pushes a normal pig an eighth as hard as a normal arrow (round 7's D378, not yet a station).
 */
public final class SelfTestR9 implements SelfTestPart {
    private static final int K = -3;
    private static final int OX = SelfTestPart.origin(32), OY = 104, OZ = SelfTestPart.origin(32);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 30, OY + 12, OZ + 12);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final BlockPos HEAVY = new BlockPos(OX + 2, OY, OZ + 2), LIGHT = new BlockPos(OX + 6, OY, OZ + 2),
            MID = new BlockPos(OX + 10, OY, OZ + 2);
    private static final int BUILD = 2, FINE = 3, PIGS = 5, PRESSED = 15, LEAVE = 16, RELEASED = 50, END = 60;

    private final List<Entity> bodies = new ArrayList<>();
    private Pig heavy;

    @Override
    public String name() {
        return "R9";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R9 play-test 7: " + what);
    }

    private static Cell fine(BlockPos world, int dx, int dy, int dz) {
        return new Cell(K, (world.getX() << -K) + dx, (world.getY() << -K) + dy, (world.getZ() << -K) + dz);
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    private static boolean powered(LatticeWorld w, BlockPos plate) {
        BlockState s = state(w, fine(plate, 4, 1, 4));
        return s.is(Blocks.STONE_PRESSURE_PLATE) && s.getValue(PressurePlateBlock.POWERED);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == 1) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == BUILD) {
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int x = AREA.minX(); x < AREA.maxX(); x++)
                    for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                        for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            } else if (tick == FINE) {
                boolean ok = true;
                for (BlockPos p : new BlockPos[]{HEAVY, LIGHT, MID}) {
                    for (int dx = 0; dx < 8; dx++)
                        for (int dz = 0; dz < 8; dz++) ok &= w.place(K, fine(p, dx, 0, dz).x(), fine(p, dx, 0, dz).y(), fine(p, dx, 0, dz).z(), STONE, true) == null;
                    Cell c = fine(p, 4, 1, 4);
                    ok &= w.place(K, c.x(), c.y(), c.z(), Blocks.STONE_PRESSURE_PLATE.defaultBlockState(), true) == null;
                }
                check(ok, "place the 1/8 stone floors and the three 1/8 stone pressure plates");
            } else if (tick == PIGS) {
                heavy = pig(world, HEAVY, null);
                pig(world, LIGHT, 1.0D / 64.0D);
                pig(world, MID, 1.0D / 16.0D);
                reach(world);
                knockback(world);
            } else if (tick == PRESSED) {
                check(powered(w, HEAVY), "a normal pig on a 1/8 stone pressure plate presses it (D403)");
                check(!powered(w, LIGHT), "a 1/64 pig is too light for a 1/8 stone pressure plate (D403)");
                check(powered(w, MID), "a 1/16 pig on a 1/8 stone pressure plate presses it (D403)");
            } else if (tick == LEAVE) {
                if (heavy != null) heavy.discard();
            } else if (tick == RELEASED) {
                check(!powered(w, HEAVY), "the 1/8 plate comes up again once the normal pig has left (its re-check counts alike)");
                check(powered(w, MID), "... while the 1/16 pig still holds the other one down");
            } else if (tick == END) {
                for (Entity e : bodies) {
                    Bodies.setTestSize(e, null);
                    e.discard();
                }
                bodies.clear();
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R9 self-test step {} failed", tick, e);
            check(false, "step at tick " + tick + " threw " + e);
        }
    }

    private Pig pig(ServerLevel world, BlockPos cell, Double size) {
        Pig p = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        if (p == null) return null;
        // on the 1/8 floor, over the plate's 1/8 cell (4..5 eighths of the world cell)
        p.snapTo(cell.getX() + 0.5625D, cell.getY() + 0.125D, cell.getZ() + 0.5625D, 0.0F, 0.0F);
        p.setNoAi(true);
        p.setOnGround(true);
        if (size != null) Bodies.setTestSize(p, size);
        world.addFreshEntity(p);
        bodies.add(p);
        return p;
    }

    private <T extends Mob> T mob(ServerLevel world, net.minecraft.world.entity.EntityType<T> type, double x, double z, Double size) {
        T m = type.create(world, EntitySpawnReason.COMMAND);
        if (m == null) return null;
        m.snapTo(x, OY + 6, z, 0.0F, 0.0F);
        m.setNoAi(true);
        if (size != null) Bodies.setTestSize(m, size);
        world.addFreshEntity(m);
        bodies.add(m);
        return m;
    }

    /** D404: the reach past the mob's own box is vanilla's times the mob's size; the target is {@code gap} past it. */
    private void reach(ServerLevel world) {
        double[][] cases = {{1.0D / 8.0D, 0.5D, 0}, {1.0D, 0.5D, 1}, {8.0D, 2.0D, 1}};
        String[] what = {"a 1/8 zombie doesn't reach a pig half a block past its box (vanilla's 0.83 blocks, scaled: 0.10)",
                "a normal zombie reaches a pig half a block past its box", "an 8x zombie reaches a pig two blocks past its box (6.6 blocks)"};
        for (int i = 0; i < cases.length; i++) {
            double size = cases[i][0], gap = cases[i][1];
            double x = OX + 16.5D + 4.0D * i, z = OZ + 8.5D;
            Mob zombie = mob(world, EntityTypes.ZOMBIE, x, z, size == 1.0D ? null : size);
            Mob target = mob(world, EntityTypes.PIG, x, z, null);
            if (zombie == null || target == null) {
                check(false, what[i] + ": no mobs");
                continue;
            }
            AABB zb = zombie.getBoundingBox();
            double half = (zb.maxX - zb.minX) / 2.0D + (target.getBoundingBox().maxX - target.getBoundingBox().minX) / 2.0D;
            target.snapTo(x + half + gap, OY + 6, z, 0.0F, 0.0F);
            boolean in = zombie.isWithinMeleeAttackRange(target);
            check(in == (cases[i][2] == 1), what[i] + " (in range: " + in + ", size " + Bodies.size(zombie) + ")");
        }
    }

    /** D378 (round 7): a 1/8 arrow pushes a normal pig an eighth as hard as a normal arrow (Gulliver's rule, the arrow as attacker). */
    private void knockback(ServerLevel world) {
        double[] speed = new double[2];
        for (int i = 0; i < 2; i++) {
            double x = OX + 4.5D + 6.0D * i, z = OZ + 10.5D;
            Mob pig = mob(world, EntityTypes.PIG, x, z, null);
            net.minecraft.world.entity.projectile.arrow.Arrow arrow = EntityTypes.ARROW.create(world, EntitySpawnReason.COMMAND);
            if (pig == null || arrow == null) {
                check(false, "knockback: no pig or arrow");
                return;
            }
            pig.setNoGravity(true);
            arrow.snapTo(x - 1.0D, OY + 6.4D, z, 0.0F, 0.0F);
            if (i == 1) arrow.addTag(gulliverblocks.matter.Exporter.HOME + K);
            pig.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            pig.hurtServer(world, world.damageSources().arrow(arrow, null), 1.0F);
            speed[i] = pig.getDeltaMovement().horizontalDistance();
        }
        double ratio = speed[0] > 0.0D ? speed[1] / speed[0] : Double.NaN;
        check(Math.abs(ratio - 0.125D) < 1.0E-3D, String.format(java.util.Locale.ROOT,
                "a 1/8 arrow pushes a normal pig an eighth as hard as a normal one (D378): %.4f vs %.4f, ratio %.4f", speed[1], speed[0], ratio));
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
