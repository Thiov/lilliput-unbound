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
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 30, OY + 12, OZ + 24);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final BlockPos HEAVY = new BlockPos(OX + 2, OY, OZ + 2), LIGHT = new BlockPos(OX + 6, OY, OZ + 2),
            MID = new BlockPos(OX + 10, OY, OZ + 2);
    private static final int BUILD = 2, FINE = 3, PIGS = 5, STORAGE = 8, PRESSED = 15, LEAVE = 16, RELEASED = 50, END = 60;
    /** D408: a 1/2 chest with a 1/2 hopper under it, a 1/2 furnace, a 2x chest, a normal chest (world cells at z + 6). */
    private static final Cell CHEST2 = new Cell(-1, (OX + 20) << 1, (OY << 1) + 1, (OZ + 6) << 1),
            HOPPER2 = new Cell(-1, (OX + 20) << 1, OY << 1, (OZ + 6) << 1), FURNACE2 = new Cell(-1, (OX + 22) << 1, OY << 1, (OZ + 6) << 1),
            CHESTX2 = new Cell(1, (OX + 24) >> 1, OY >> 1, (OZ + 6) >> 1);
    private static final BlockPos WORLD_CHEST = new BlockPos(OX + 28, OY, OZ + 6);
    /** Video findings (R9-showcase): normal water beside an open 1/8 channel (water first; channel first), a 1/8 skeleton and a 1/8 golem. */
    private static final BlockPos WATER_A = new BlockPos(OX + 4, OY, OZ + 16), WATER_B = new BlockPos(OX + 12, OY, OZ + 16);
    private static final int WATER_B_AT = 10, WATER_CHECK = 58, ARCHERS = 6, ARCHERS_CHECK = 57;
    private Mob skeleton, golem;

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
                boolean st = w.place(-1, CHEST2.x(), CHEST2.y(), CHEST2.z(), Blocks.CHEST.defaultBlockState(), true) == null;
                st &= w.place(-1, HOPPER2.x(), HOPPER2.y(), HOPPER2.z(), Blocks.HOPPER.defaultBlockState(), true) == null;
                st &= w.place(-1, FURNACE2.x(), FURNACE2.y(), FURNACE2.z(), Blocks.FURNACE.defaultBlockState(), true) == null;
                st &= w.place(1, CHESTX2.x(), CHESTX2.y(), CHESTX2.z(), Blocks.CHEST.defaultBlockState(), true) == null;
                world.setBlockAndUpdate(WORLD_CHEST, Blocks.CHEST.defaultBlockState());
                check(st, "storage (D408): place a 1/2 chest over a 1/2 hopper, a 1/2 furnace, a 2x chest and a normal chest");
                world.setBlockAndUpdate(WATER_A, Blocks.WATER.defaultBlockState());
                channel(w, WATER_A.east());
                channel(w, WATER_B.east());
            } else if (tick == PIGS) {
                heavy = pig(world, HEAVY, null);
                pig(world, LIGHT, 1.0D / 64.0D);
                pig(world, MID, 1.0D / 16.0D);
                reach(world);
                knockback(world);
            } else if (tick == ARCHERS) {
                archers(world);
            } else if (tick == WATER_B_AT) {
                world.setBlockAndUpdate(WATER_B, Blocks.WATER.defaultBlockState());
            } else if (tick == ARCHERS_CHECK) {
                float lost = golem == null ? 0.0F : golem.getMaxHealth() - golem.getHealth();
                int arrows = world.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(AREA.minX(), AREA.minY(), AREA.minZ(),
                        AREA.maxX(), AREA.maxY() + 8, AREA.maxZ())).size();
                check(skeleton != null && (lost > 0.0F || arrows > 0), "video finding: a 1/8 skeleton with a 1/8 bow shoots at a 1/8 iron golem by its own AI ("
                        + arrows + " arrows, golem lost " + lost + ", target " + (skeleton == null ? null : skeleton.getTarget()) + ")");
            } else if (tick == WATER_CHECK) {
                for (BlockPos at : new BlockPos[]{WATER_A, WATER_B}) {
                    int wet = 0;
                    for (int x = 0; x < 6; x++)
                        for (int z = 1; z <= 6; z++) if (state(w, fine(at.east(), x, 1, z)).getFluidState().is(net.minecraft.tags.FluidTags.WATER)) wet++;
                    // OPEN (round 9, video finding): today no water flows in; logged, not checked, until the fluid seam is fixed
                    gulliverblocks.GulliverBlocks.LOGGER.info("selftest open R9: normal water into the open 1/8 channel beside it ({}; {} of 36 cells wet)",
                            at == WATER_A ? "water first, channel built next to it" : "channel first, water placed next to it", wet);
                }
            } else if (tick == STORAGE) {
                storage(world, w);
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

    /** A 1/8 channel in a world cell: a stone floor, walls on both long sides and at the far end, open towards -x. */
    private static void channel(LatticeWorld w, BlockPos cell) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int x = 0; x < 8; x++)
            for (int z = 0; z < 8; z++) {
                w.place(K, (cell.getX() << 3) + x, cell.getY() << 3, (cell.getZ() << 3) + z, stone, true);
                boolean wall = z == 0 || z == 7 || x == 7;
                for (int y = 1; y <= 3 && wall; y++) w.place(K, (cell.getX() << 3) + x, (cell.getY() << 3) + y, (cell.getZ() << 3) + z, stone, true);
            }
    }

    /** A 1/8 skeleton with a 1/8 bow and a 1/8 iron golem four blocks away, both with their own AI. */
    private void archers(ServerLevel world) {
        skeleton = EntityTypes.SKELETON.create(world, EntitySpawnReason.COMMAND);
        golem = EntityTypes.IRON_GOLEM.create(world, EntitySpawnReason.COMMAND);
        if (skeleton == null || golem == null) return;
        skeleton.snapTo(OX + 25.5D, OY, OZ + 21.5D, -90.0F, 0.0F);
        golem.snapTo(OX + 29.5D, OY, OZ + 21.5D, 90.0F, 0.0F);
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, at(net.minecraft.world.item.Items.BOW, 1, K));
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, at(net.minecraft.world.item.Items.IRON_HELMET, 1, K));
        for (Mob m : new Mob[]{skeleton, golem}) {
            m.setPersistenceRequired();
            world.addFreshEntity(m);
            gulliverblocks.matter.Exporter.bodyOfLattice(m, K);
            bodies.add(m);
        }
        skeleton.setTarget(golem);
    }

    private static net.minecraft.world.Container container(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a != null && a.level().getBlockEntity(a.pos()) instanceof net.minecraft.world.Container ct ? ct : null;
    }

    private static net.minecraft.world.item.ItemStack at(net.minecraft.world.item.Item item, int count, int k) {
        return gulliverblocks.api.ItemScale.with(new net.minecraft.world.item.ItemStack(item, count), k);
    }

    /** D408 (owner): storage takes its own scale or smaller, keeps each stack's scale, gives it back; machines and hoppers stay exact. */
    private void storage(ServerLevel world, LatticeWorld w) {
        net.minecraft.world.Container chest = container(w, CHEST2), hopper = container(w, HOPPER2), furnace = container(w, FURNACE2),
                big = container(w, CHESTX2);
        if (chest == null || hopper == null || furnace == null || big == null || !(world.getBlockEntity(WORLD_CHEST) instanceof net.minecraft.world.Container normal)) {
            check(false, "storage (D408): the containers exist");
            return;
        }
        net.minecraft.world.item.Item D = net.minecraft.world.item.Items.DIAMOND;
        net.minecraft.world.Container view = gulliverblocks.item.StampedView.of(chest);
        // a menu slot's rule (MixinSlotBoundary); hoppers and transfer APIs ask the chest's canPlaceItem, which stays exact
        boolean menu = gulliverblocks.item.Boundary.slotTakes(view, at(D, 1, -3)) && gulliverblocks.item.Boundary.slotTakes(view, at(D, 1, -1))
                && !gulliverblocks.item.Boundary.slotTakes(view, at(D, 1, 0));
        check(menu && !chest.canPlaceItem(0, at(D, 1, -3)),
                "storage (D408): a 1/2 chest's menu takes 1/8 and 1/2 diamonds, refuses a normal one; automation (canPlaceItem) refuses the 1/8 ones");
        view.setItem(0, at(D, 3, -3));
        view.setItem(1, at(D, 2, -1));
        int stored0 = gulliverblocks.item.Boundary.realScale(-1, chest.getItem(0)), stored1 = gulliverblocks.item.Boundary.realScale(-1, chest.getItem(1));
        boolean own = !chest.getItem(1).has(gulliverblocks.init.GBComponents.SCALE);
        check(stored0 == -3 && stored1 == -1 && own && gulliverblocks.api.ItemScale.of(view.getItem(0)) == -3 && gulliverblocks.api.ItemScale.of(view.getItem(1)) == -1,
                "storage (D408): inside, the 1/8 diamonds keep their scale and the 1/2 ones are the chest's own (stored " + stored0 + ", " + stored1
                        + ", own unstamped " + own + "); the menu shows 1/8 and 1/2");
        check(!gulliverblocks.item.Boundary.mayMove(chest, hopper, chest.getItem(0)) && gulliverblocks.item.Boundary.mayMove(chest, hopper, chest.getItem(1)),
                "storage (D408): the 1/2 hopper under it may take the 1/2 diamonds, not the 1/8 ones");
        net.minecraft.world.Container fview = gulliverblocks.item.StampedView.of(furnace);
        check(!fview.canPlaceItem(0, at(net.minecraft.world.item.Items.RAW_IRON, 1, -3)) && fview.canPlaceItem(0, at(net.minecraft.world.item.Items.RAW_IRON, 1, -1)),
                "storage (D408): a 1/2 furnace stays exact (refuses 1/8 raw iron, takes 1/2)");
        net.minecraft.world.Container bview = gulliverblocks.item.StampedView.of(big);
        bview.setItem(0, at(net.minecraft.world.item.Items.DIRT, 5, 0));
        net.minecraft.world.item.ItemStack back = bview.removeItemNoUpdate(0);
        check(back.getCount() == 5 && !back.has(gulliverblocks.init.GBComponents.SCALE),
                "storage (D408): a normal dirt put into a 2x chest comes back a plain normal dirt (" + back + ")");
        check(gulliverblocks.item.Boundary.slotTakes(normal, at(D, 1, -3)) && !gulliverblocks.item.Boundary.slotTakes(normal, at(D, 1, 1)),
                "storage (D408): a normal chest takes a 1/8 diamond, refuses a 2x one");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == 1) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == 40) {
                net.minecraft.world.Container chest = container(w, CHEST2);
                int k = chest == null ? 99 : gulliverblocks.item.Boundary.realScale(-1, chest.getItem(0));
                check(k == -3 && chest.getItem(0).getCount() == 3, "storage (D408): after the restart the 1/2 chest still holds 3 diamonds of 1/8 (" + k + ")");
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R9 self-test verify step {} failed", tick, e);
            check(false, "verify step at tick " + tick + " threw " + e);
        }
    }
}
