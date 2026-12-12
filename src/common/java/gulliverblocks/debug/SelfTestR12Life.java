package gulliverblocks.debug;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Round 12 life, the owner's play-test 8 (part index 35): babies of scaled animals and drop velocity at scale.
 *
 * <p>Drops (D436): a 1/8 cow's 1/8 beef and leather pop with vanilla's speed in their own blocks (vanilla x 1/8 in the
 * world), rise as high and slide as far as a normal cow's normal beef does in its own; a 2x cow's 2x beef the same at
 * 2x. A body's hand drop (Q) and spill leave its hand at vanilla's height in its units and fly at vanilla's speed in the
 * smaller of its and the item's units; a 1/8 sheep's wool comes off its back, not a block above it; a normal chest's
 * 1/8 contents spill at 1/8 of vanilla's speed; a broken 1/8 dirt hops at 1/8 (D293's export, unchanged).
 *
 * <p>Breeding (D434, D437): two 1/8 cows make a 1/8 calf, two normal cows a normal one; a normal and a 1/8 animal
 * don't mate (cows, horses, wolves); two 1/8 sniffers lay a 1/8 egg; a 1/8 spawn egg on a normal cow makes a 1/8 calf;
 * two 1/8 villagers have a 1/8 child; a 1/8 slime splits into 1/8 slimes; a cured 1/8 zombie villager stays 1/8; a 1/8
 * frog lays its spawn as a 1/8 block on 1/8 water; a 1/8 cow in love looks for a partner within 8 of its own blocks.
 * After the restart the 1/8 calf is still of lattice -3. Grazing (D435): a 1/8 sheep on a normal grass block leaves it grass,
 * on a 1/8 grass block turns that to 1/8 dirt; both regrow their wool.
 */
public final class SelfTestR12Life implements SelfTestPart {
    private static final int K = -3;
    private static final double TINY = 0.125D;
    private static final int OX = SelfTestPart.origin(35), OY = 104, OZ = SelfTestPart.origin(35);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 72, OY + 12, OZ + 40);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    /**
     * The part starts at tick 21, after the other parts' early fixed-tick checks (R7's comparators at tick 12 need their
     * fresh chunks ticking by then), so its 35 fresh chunks add nothing to the chunk work of those ticks; its mobs go at
     * tick 33, before P7 counts lattice -3's monsters against their cap.
     */
    private static final int FORCE = 21, BUILD = 22, FINE = 23, DROPS = 25, HANDS = 28, BREED = 32, CLEAN = 33, MEASURED = 86, END = 90;
    /** The frog's fine cell (lattice -3): it stands on a 1/8 stone with a 1/8 water source east of that stone. */
    private static final int FROG_X = ((OX + 50) << 3) + 3, FROG_Y = (OY << 3) + 1, FROG_Z = ((OZ + 28) << 3) + 3;
    private static final BlockPos CALF_AT = new BlockPos(OX + 2, OY, OZ + 20);
    /** Grazing (play-test 8 showcase finding): normal grass blocks under a 1/8 and a normal sheep, a 1/8 grass block under another 1/8 one. */
    private static final BlockPos GRAZE_NORMAL = new BlockPos(OX + 4, OY - 1, OZ + 36), GRAZE_CONTROL = new BlockPos(OX + 16, OY - 1, OZ + 36);
    private static final int GRASS_X = ((OX + 10) << 3) + 3, GRASS_Y = OY << 3, GRASS_Z = ((OZ + 36) << 3) + 3;
    /** A 1/8 bed (foot; its head is east of it) on the normal floor, for the 1/8 villagers' child (D437). */
    private static final int BED_X = ((OX + 62) << 3) + 2, BED_Y = OY << 3, BED_Z = ((OZ + 20) << 3) + 4;

    private final List<Entity> bodies = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private final List<ItemEntity> others = new ArrayList<>();

    /** A cow's drop: where it appeared, how fast, its cow's size class (0 normal, 1 1/8, 2 2x), how high it rose. */
    private static final class Drop {
        ItemEntity item;
        Vec3 at, v0;
        int cls, scale;
        double rise;
    }

    private static final double[] SCALE = {1.0D, TINY, 2.0D};
    private static final String[] NAME = {"normal", "1/8", "2x"};

    @Override
    public String name() {
        return "R12 life";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R12 life: " + what);
    }

    private static String f(double d) {
        return String.format(Locale.ROOT, "%.4f", d);
    }

    private static String v(Vec3 v) {
        return "(" + f(v.x) + ", " + f(v.y) + ", " + f(v.z) + ")";
    }

    private static ItemStack at(Item item, int count, int k) {
        return ItemScale.with(new ItemStack(item, count), k);
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == FORCE) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == BUILD) {
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int x = AREA.minX(); x < AREA.maxX(); x++)
                    for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                        for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            } else if (tick == FINE) {
                boolean ok = w.place(K, FROG_X, FROG_Y - 1, FROG_Z, STONE, true) == null;
                check(ok, "place the 1/8 stone the frog stands on");
                BlockState bed = Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState()
                        .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
                boolean b = w.place(K, BED_X, BED_Y, BED_Z, bed.setValue(net.minecraft.world.level.block.AbstractBedBlock.PART,
                        net.minecraft.world.level.block.state.properties.BedPart.FOOT), true) == null;
                b &= w.place(K, BED_X + 1, BED_Y, BED_Z, bed.setValue(net.minecraft.world.level.block.AbstractBedBlock.PART,
                        net.minecraft.world.level.block.state.properties.BedPart.HEAD), true) == null;
                check(b, "place a 1/8 bed for the 1/8 villagers");
                world.setBlock(GRAZE_NORMAL, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                world.setBlock(GRAZE_CONTROL, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                check(w.place(K, GRASS_X, GRASS_Y, GRASS_Z, Blocks.GRASS_BLOCK.defaultBlockState(), true) == null, "place a 1/8 grass block for a 1/8 sheep");
            } else if (tick == DROPS) {
                cows(world);
                blockDrop(world, w);
            } else if (tick > DROPS && tick < MEASURED) {
                for (Drop d : drops) if (!d.item.isRemoved()) d.rise = Math.max(d.rise, d.item.getY() - d.at.y);
                if (tick == HANDS) {
                    hands(world);
                    sheep(world);
                    containers(world);
                } else if (tick == BREED) {
                    breeding(world);
                    frogspawn(world, w);
                    partners(world);
                    villagerBed(world, w);
                    grazing(world, w);
                } else if (tick == CLEAN) {
                    // the mobs go as soon as they are checked: 1/8 ones (home -3) count against lattice -3's caps,
                    // which P7 checks a little later (its natural passes must stop exactly at the cap)
                    for (Entity e : bodies) {
                        Bodies.setTestSize(e, null);
                        if (!e.isRemoved()) e.discard();
                    }
                    bodies.clear();
                }
            } else if (tick == MEASURED) {
                judgeDrops();
            } else if (tick == END) {
                for (Drop d : drops) d.item.discard();
                for (ItemEntity e : others) e.discard();
                for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(AREA.minX(), AREA.minY(), AREA.minZ(), AREA.maxX(), AREA.maxY(), AREA.maxZ()))) e.discard();
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R12 life self-test step {} failed", tick, e);
            check(false, "step at tick " + tick + " threw " + e);
        }
    }

    // ------------------------------------------------------------------ drop velocity (D436)

    private <T extends Mob> T mob(ServerLevel world, net.minecraft.world.entity.EntityType<T> type, double x, double y, double z, Double testSize) {
        T m = type.create(world, EntitySpawnReason.COMMAND);
        if (m == null) return null;
        m.snapTo(x, y, z, 0.0F, 0.0F);
        m.setNoAi(true);
        if (testSize != null) {
            Bodies.setTestSize(m, testSize);
            m.refreshDimensions();
        }
        world.addFreshEntity(m);
        bodies.add(m);
        return m;
    }

    /** Six normal, six 1/8 and four 2x cows, killed where they stand; every item each drops is followed. */
    private void cows(ServerLevel world) {
        int[] count = {6, 6, 4};
        int i = 0;
        for (int c = 0; c < 3; c++)
            for (int n = 0; n < count[c]; n++, i++) {
                double x = OX + 2.5D + 4.0D * i, z = OZ + 2.5D;
                Mob cow = mob(world, EntityTypes.COW, x, OY, z, c == 0 ? null : SCALE[c]);
                if (cow == null) continue;
                AABB around = new AABB(x - 1.5D, OY - 1.0D, z - 1.5D, x + 1.5D, OY + 3.0D, z + 1.5D);
                List<ItemEntity> before = world.getEntitiesOfClass(ItemEntity.class, around);
                cow.hurtServer(world, world.damageSources().generic(), 1000.0F);
                // the cow's own drops only (not a sapling from leaves decaying nearby)
                for (ItemEntity it : world.getEntitiesOfClass(ItemEntity.class, around,
                        e -> !before.contains(e) && (e.getItem().is(Items.BEEF) || e.getItem().is(Items.LEATHER)))) {
                    Drop d = new Drop();
                    d.scale = ItemScale.of(it.getItem());
                    d.item = it;
                    d.at = it.position();
                    d.v0 = it.getDeltaMovement();
                    d.cls = c;
                    drops.add(d);
                }
            }
    }

    private void judgeDrops() {
        int[] n = new int[3], rested = new int[3];
        double[] rise = new double[3], dist = new double[3], vyErr = new double[3], vh = new double[3], vyOwn = new double[3];
        int[] wrongScale = new int[3];
        int[] lattice = {0, K, 1};
        for (Drop d : drops) {
            double s = SCALE[d.cls];
            n[d.cls]++;
            rise[d.cls] += d.rise / s;
            Vec3 now = d.item.position();
            // a drop merged into another one has no resting place of its own
            if (!d.item.isRemoved()) {
                rested[d.cls]++;
                dist[d.cls] += Math.hypot(now.x - d.at.x, now.z - d.at.z) / s;
            }
            if (Math.abs(d.v0.y - 0.2D * s) / s >= vyErr[d.cls]) vyOwn[d.cls] = d.v0.y / s;
            vyErr[d.cls] = Math.max(vyErr[d.cls], Math.abs(d.v0.y - 0.2D * s) / s);
            vh[d.cls] = Math.max(vh[d.cls], Math.hypot(d.v0.x, d.v0.z) / s);
            if (d.scale != lattice[d.cls]) wrongScale[d.cls]++;
        }
        for (int c = 0; c < 3; c++) {
            if (n[c] > 0) rise[c] /= n[c];
            if (rested[c] > 0) dist[c] /= rested[c];
        }
        check(n[0] > 0 && vyErr[0] < 1.0E-6D && vh[0] <= 0.1D * Math.sqrt(2.0D) + 1.0E-9D,
                "a normal cow's drops pop at vanilla's speed (" + n[0] + " drops; up 0.2, sideways at most " + f(vh[0]) + ")");
        for (int c = 1; c < 3; c++) {
            String who = "a " + NAME[c] + " cow's " + NAME[c] + " drops";
            check(n[c] > 0 && wrongScale[c] == 0, who + " are " + NAME[c] + " items (" + n[c] + " drops, " + wrongScale[c] + " of another scale)");
            check(n[c] > 0 && vyErr[c] < 1.0E-6D && vh[c] <= 0.1D * Math.sqrt(2.0D) + 1.0E-9D,
                    who + " pop at vanilla's speed in their own blocks (D436): up " + f(vyOwn[c]) + " of their blocks a tick (vanilla 0.2), sideways at most " + f(vh[c]));
            double r = rise[0] > 0.0D ? rise[c] / rise[0] : Double.NaN;
            check(Math.abs(r - 1.0D) < 0.15D, who + " rise as high in their own blocks as a normal cow's normal drops (D436): "
                    + f(rise[c]) + " vs " + f(rise[0]) + " (ratio " + f(r) + ")");
            double q = dist[0] > 0.0D ? dist[c] / dist[0] : Double.NaN;
            check(q > 0.5D && q < 2.0D, who + " land as far in their own blocks as a normal cow's normal drops, on average (D436): "
                    + f(dist[c]) + " vs " + f(dist[0]) + " (ratio " + f(q) + ")");
        }
    }

    /** A broken 1/8 dirt (D293's hop): its drop leaves the lattice at vanilla's speed x 1/8. */
    private void blockDrop(ServerLevel world, LatticeWorld w) {
        Cell c = new Cell(K, (OX + 44) << 3, OY << 3, (OZ + 10) << 3);
        if (w.place(K, c.x(), c.y(), c.z(), Blocks.DIRT.defaultBlockState(), true) != null) {
            check(false, "place a 1/8 dirt to break");
            return;
        }
        LatticeWorld.At a = w.at(c);
        if (a == null) {
            check(false, "the 1/8 dirt's lattice level");
            return;
        }
        a.level().destroyBlock(a.pos(), true);
        double x = (c.x() + 0.5D) / 8.0D, z = (c.z() + 0.5D) / 8.0D;
        List<ItemEntity> got = world.getEntitiesOfClass(ItemEntity.class, new AABB(x - 0.5D, OY - 0.5D, z - 0.5D, x + 0.5D, OY + 1.0D, z + 0.5D));
        boolean ok = !got.isEmpty();
        StringBuilder sb = new StringBuilder();
        for (ItemEntity it : got) {
            Vec3 v0 = it.getDeltaMovement();
            ok &= ItemScale.of(it.getItem()) == K && Math.abs(v0.y - 0.2D * TINY) < 1.0E-6D && Math.hypot(v0.x, v0.z) <= 0.1D * Math.sqrt(2.0D) * TINY + 1.0E-9D;
            sb.append(v(v0)).append(' ');
            others.add(it);
        }
        check(ok, "a broken 1/8 dirt's drop hops at vanilla's speed x 1/8 (D293's export): " + sb);
    }

    /**
     * A body's hand drop (Q): it leaves the hand (0.3 below the eyes in the body's units) at vanilla's speed in the
     * smaller of the body's and the item's units (D436). Facing +z, level: forward 0.28..0.32, up 0..0.2 (vanilla).
     */
    private void hands(ServerLevel world) {
        double[][] cases = {{TINY, K}, {1.0D, K}, {TINY, 0}, {1.0D, 0}};
        String[] what = {"a 1/8 body's 1/8 dirt", "a normal body's 1/8 dirt", "a 1/8 body's normal dirt", "a normal body's normal dirt (vanilla)"};
        for (int i = 0; i < cases.length; i++) {
            double size = cases[i][0];
            int k = (int) cases[i][1];
            //#if MC >= 1.21.2
            Mob z = mob(world, EntityTypes.ZOMBIE, OX + 2.5D + 6.0D * i, OY, OZ + 10.5D, size == 1.0D ? null : size);
            if (z == null) continue;
            z.setYRot(0.0F);
            z.setXRot(0.0F);
            ItemEntity it = ((gulliverblocks.mixin.LivingEntityDropInvokerR12L) z).gb$r12lCreateDrop(at(Items.DIRT, 1, k), false, true);
            if (it == null) {
                check(false, what[i] + ": no drop");
                continue;
            }
            double hand = z.getEyeY() - it.getY();
            world.addFreshEntity(it);
            others.add(it);
            //#else
            //$$ // before 1.21.2 only a player drops from its hand (Player.drop, which adds the item itself): the body is a
            //$$ // player of that size (D452)
            //$$ com.mojang.authlib.GameProfile profile = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("r12l_hand" + i).getBytes()), "r12l_hand" + i);
            //$$ net.minecraft.server.level.ServerPlayer z = new net.minecraft.server.level.ServerPlayer(world.getServer(), world, profile,
            //$$         net.minecraft.server.level.ClientInformation.createDefault());
            //$$ if (size != 1.0D) Bodies.setTestSize(z, size);
            //$$ z.refreshDimensions();
            //$$ z.moveTo(OX + 2.5D + 6.0D * i, OY, OZ + 10.5D, 0.0F, 0.0F);
            //$$ ItemEntity it = z.drop(at(Items.DIRT, 1, k), false, true);
            //$$ if (it == null) {
            //$$     check(false, what[i] + ": no drop");
            //$$     continue;
            //$$ }
            //$$ double hand = z.getEyeY() - it.getY();
            //$$ others.add(it);
            //#endif
            Vec3 v0 = it.getDeltaMovement();
            double s = Math.min(Math.scalb(1.0D, k), size);
            boolean ok = Math.abs(hand - 0.3D * size) < 1.0E-4D && v0.z >= 0.28D * s - 1.0E-6D && v0.z <= 0.32D * s + 1.0E-6D
                    && v0.y >= -1.0E-6D && v0.y <= 0.2D * s + 1.0E-6D && Math.abs(v0.x) <= 0.02D * s + 1.0E-6D;
            check(ok, what[i] + " leaves the hand " + f(hand) + " below the eyes (expected " + f(0.3D * size) + ") at " + v(v0)
                    + " (expected vanilla x " + s + ", D436)");
        }
    }

    /** A 1/8 sheep's sheared wool: 1/8 wool, from its back (vanilla's 1 block up, in its units), at vanilla's speed x 1/8. */
    private void sheep(ServerLevel world) {
        Mob sheep = mob(world, EntityTypes.SHEEP, OX + 30.5D, OY, OZ + 10.5D, TINY);
        if (!(sheep instanceof net.minecraft.world.entity.Shearable s)) {
            check(false, "a sheep to shear");
            return;
        }
        s.shear(world, SoundSource.PLAYERS, new ItemStack(Items.SHEARS));
        List<ItemEntity> got = world.getEntitiesOfClass(ItemEntity.class, new AABB(sheep.getX() - 1.5D, OY - 0.5D, sheep.getZ() - 1.5D, sheep.getX() + 1.5D, OY + 2.0D, sheep.getZ() + 1.5D));
        boolean ok = !got.isEmpty();
        StringBuilder sb = new StringBuilder();
        for (ItemEntity it : got) {
            Vec3 v0 = it.getDeltaMovement();
            double up = it.getY() - sheep.getY();
            ok &= ItemScale.of(it.getItem()) == K && Math.abs(up - TINY) < 1.0E-4D && v0.y >= 0.2D * TINY - 1.0E-6D && v0.y <= 0.25D * TINY + 1.0E-6D
                    && Math.abs(v0.x) <= 0.2D * TINY + 1.0E-6D && Math.abs(v0.z) <= 0.2D * TINY + 1.0E-6D;
            sb.append(ItemScale.of(it.getItem())).append(" up ").append(f(up)).append(' ').append(v(v0)).append("; ");
            others.add(it);
        }
        check(ok, "a 1/8 sheep's wool is 1/8, comes off 1/8 block up and flies at vanilla's speed x 1/8 (D436): " + sb);
    }

    /** A normal chest's contents spilled (Containers.dropContents): 1/8 items at vanilla's speed x 1/8, normal ones at vanilla's. */
    private void containers(ServerLevel world) {
        SimpleContainer box = new SimpleContainer(3);
        box.setItem(0, at(Items.DIAMOND, 3, K));
        box.setItem(1, at(Items.EMERALD, 2, K));
        box.setItem(2, at(Items.GOLD_INGOT, 1, 0));
        BlockPos pos = new BlockPos(OX + 40, OY, OZ + 10);
        net.minecraft.world.Containers.dropContents(world, pos, box);
        List<ItemEntity> got = world.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5D));
        boolean ok = got.size() >= 3;
        double t = 0.11485000171139836D;
        StringBuilder sb = new StringBuilder();
        for (ItemEntity it : got) {
            double s = Math.scalb(1.0D, ItemScale.of(it.getItem()));
            Vec3 v0 = it.getDeltaMovement();
            ok &= v0.y >= (0.2D - t) * s - 1.0E-6D && v0.y <= (0.2D + t) * s + 1.0E-6D && Math.abs(v0.x) <= t * s + 1.0E-6D && Math.abs(v0.z) <= t * s + 1.0E-6D;
            sb.append(ItemScale.of(it.getItem())).append(' ').append(v(v0)).append("; ");
            others.add(it);
        }
        check(ok, "a normal chest's 1/8 contents spill at vanilla's speed x 1/8, its normal ones at vanilla's (D436): " + sb);
    }

    // ------------------------------------------------------------------ breeding (D434, D437)

    /** An animal of lattice k (its home tag and its size: Gulliver's, or the self-test's), in love. */
    private <T extends Mob> T parent(ServerLevel world, net.minecraft.world.entity.EntityType<T> type, double x, double z, int k) {
        T m = mob(world, type, x, OY, z, null);
        if (m == null) return null;
        if (k != 0) {
            Exporter.bodyOfLattice(m, k);
            m.refreshDimensions();
        }
        if (m instanceof Animal a) a.setInLove(null);
        return m;
    }

    private static boolean ofLattice(Entity e, int k) {
        return Exporter.home(e) == k && Math.abs(Bodies.size(e) - Math.scalb(1.0D, k)) < 1.0E-6D;
    }

    private static String desc(Entity e) {
        return e == null ? "none" : "home " + Exporter.home(e) + ", size " + f(Bodies.size(e));
    }

    private <T extends Entity> T newest(ServerLevel world, Class<T> type, double x, double z, java.util.function.Predicate<T> which) {
        T best = null;
        for (T e : world.getEntitiesOfClass(type, new AABB(x - 2.0D, OY - 1.0D, z - 2.0D, x + 2.0D, OY + 3.0D, z + 2.0D), which::test)) {
            if (bodies.contains(e)) continue;
            if (best == null || e.getId() > best.getId()) best = e;
        }
        return best;
    }

    private void breeding(ServerLevel world) {
        double z0 = OZ + 20.5D;
        // two 1/8 cows: a 1/8 calf; two normal cows: a normal calf
        for (int k : new int[]{K, 0}) {
            double x = OX + (k == 0 ? 8.5D : 2.5D);
            Mob a = parent(world, EntityTypes.COW, x, z0, k), b = parent(world, EntityTypes.COW, x + 0.3D, z0, k);
            if (!(a instanceof Animal pa) || !(b instanceof Animal pb)) continue;
            boolean may = pa.canMate(pb);
            pa.spawnChildFromBreeding(world, pb);
            Animal calf = newest(world, Animal.class, x, z0, e -> e.isBaby() && e.getType() == EntityTypes.COW);
            if (calf != null) {
                calf.setNoAi(true);
                // the normal calf goes at the end; the 1/8 one stays for the verify phase
                if (k == 0) bodies.add(calf);
                else calf.setPersistenceRequired();
            }
            String who = k == 0 ? "two normal cows" : "two 1/8 cows";
            check(may && calf != null && ofLattice(calf, k), who + " mate and have a " + (k == 0 ? "normal" : "1/8") + " calf (D434): " + desc(calf));
        }
        // a normal and a 1/8 animal don't mate: cows (Animal), horses (their own rule), wolves (theirs)
        Mob c1 = parent(world, EntityTypes.COW, OX + 14.5D, z0, 0), c2 = parent(world, EntityTypes.COW, OX + 14.8D, z0, K);
        Mob h1 = parent(world, EntityTypes.HORSE, OX + 18.5D, z0, K), h2 = parent(world, EntityTypes.HORSE, OX + 20.5D, z0, 0),
                d1 = parent(world, EntityTypes.DONKEY, OX + 18.8D, z0, K);
        Mob w1 = parent(world, EntityTypes.WOLF, OX + 24.5D, z0, K), w2 = parent(world, EntityTypes.WOLF, OX + 24.8D, z0, K), w3 = parent(world, EntityTypes.WOLF, OX + 26.5D, z0, 0);
        for (Mob m : new Mob[]{h1, h2, d1}) if (m instanceof net.minecraft.world.entity.animal.equine.AbstractHorse h) h.setTamed(true);
        for (Mob m : new Mob[]{w1, w2, w3}) if (m instanceof net.minecraft.world.entity.TamableAnimal t) {
            t.setTame(true, false);
            t.setOrderedToSit(false);
        }
        boolean cows = c1 instanceof Animal a1 && c2 instanceof Animal a2 && !a1.canMate(a2) && !a2.canMate(a1);
        boolean horses = h1 instanceof Animal x1 && h2 instanceof Animal x2 && d1 instanceof Animal x3 && !x1.canMate(x2) && x1.canMate(x3);
        boolean wolves = w1 instanceof Animal y1 && w2 instanceof Animal y2 && w3 instanceof Animal y3 && y1.canMate(y2) && !y1.canMate(y3) && !y3.canMate(y1);
        check(cows, "a normal cow and a 1/8 cow in love don't mate (D434)");
        check(horses, "a 1/8 horse doesn't mate with a normal horse, does with a 1/8 donkey (D434)");
        check(wolves, "two tame 1/8 wolves mate, a 1/8 and a normal one don't (D434)");
        // two 1/8 sniffers lay a 1/8 egg (an item)
        Mob s1 = parent(world, EntityTypes.SNIFFER, OX + 30.5D, z0, K), s2 = parent(world, EntityTypes.SNIFFER, OX + 30.8D, z0, K);
        if (s1 instanceof Animal sa && s2 instanceof Animal sb) {
            sa.spawnChildFromBreeding(world, sb);
            ItemEntity egg = newest(world, ItemEntity.class, OX + 30.5D, z0, e -> e.getItem().is(Items.SNIFFER_EGG));
            if (egg != null) others.add(egg);
            Vec3 v0 = egg == null ? Vec3.ZERO : egg.getDeltaMovement();
            check(egg != null && ItemScale.of(egg.getItem()) == K && v0.y <= 0.2D * TINY + 1.0E-6D,
                    "two 1/8 sniffers lay a 1/8 egg that pops at vanilla's speed x 1/8 (D434, D436): " + (egg == null ? "none" : ItemScale.of(egg.getItem()) + " " + v(v0)));
        }
        // a 1/8 cow spawn egg used on a normal cow: a 1/8 calf (the egg is its matter, D340)
        Mob mother = parent(world, EntityTypes.COW, OX + 36.5D, z0, 0);
        if (mother != null) {
            Vec3 p = mother.position();
            ItemStack eggStack = at(Items.COW_SPAWN_EGG, 1, K);
            //#if MC >= 26.1
            java.util.Optional<Mob> baby = net.minecraft.world.item.SpawnEggItem.spawnOffspringFromSpawnEgg(null, mother, EntityTypes.COW, world, p, eggStack);
            //#else
            //$$ java.util.Optional<Mob> baby = ((net.minecraft.world.item.SpawnEggItem) Items.COW_SPAWN_EGG).spawnOffspringFromSpawnEgg(null, mother, EntityTypes.COW, world, p, eggStack);
            //#endif
            baby.ifPresent(bodies::add);
            check(baby.isPresent() && ofLattice(baby.get(), K), "a 1/8 cow spawn egg on a normal cow makes a 1/8 calf (D434): " + desc(baby.orElse(null)));
        }
        // two 1/8 villagers: a 1/8 child (vanilla's birth, without the bed search)
        Mob v1 = parent(world, EntityTypes.VILLAGER, OX + 40.5D, z0, K), v2 = parent(world, EntityTypes.VILLAGER, OX + 40.8D, z0, K);
        if (v1 instanceof net.minecraft.world.entity.npc.villager.Villager va && v2 instanceof net.minecraft.world.entity.npc.villager.Villager vb) {
            java.util.Optional<net.minecraft.world.entity.npc.villager.Villager> child = ((gulliverblocks.mixin.VillagerMakeLoveInvokerR12L) new net.minecraft.world.entity.ai.behavior.VillagerMakeLove())
                    .gb$r12lBreed(world, va, vb);
            child.ifPresent(bodies::add);
            check(child.isPresent() && ofLattice(child.get(), K), "two 1/8 villagers have a 1/8 child (D434): " + desc(child.orElse(null)));
        }
        // a 1/8 slime of size 2 splits into 1/8 slimes; a cured 1/8 zombie villager stays 1/8 (both are conversions)
        var slime = EntityTypes.SLIME.create(world, EntitySpawnReason.COMMAND);
        if (slime != null) {
            slime.setSize(2, true);
            slime.snapTo(OX + 46.5D, OY, z0, 0.0F, 0.0F);
            slime.setNoAi(true);
            world.addFreshEntity(slime);
            bodies.add(slime);
            Exporter.bodyOfLattice(slime, K);
            slime.refreshDimensions();
            slime.setHealth(0.0F);
            slime.remove(Entity.RemovalReason.KILLED);
            // gone: discarding it again at the end would split it again (1.21.10's split then adds a null child)
            bodies.remove(slime);
            List<Mob> kids = world.getEntitiesOfClass(Mob.class, new AABB(OX + 44.5D, OY - 1.0D, z0 - 2.0D, OX + 48.5D, OY + 3.0D, z0 + 2.0D),
                    e -> e.getType() == EntityTypes.SLIME && e != slime);
            bodies.addAll(kids);
            boolean all = !kids.isEmpty();
            StringBuilder sb = new StringBuilder();
            for (Mob kid : kids) {
                all &= ofLattice(kid, K);
                sb.append(desc(kid)).append("; ");
            }
            check(all, "a 1/8 slime splits into 1/8 slimes (" + kids.size() + ": " + sb + ")");
        }
        var zombie = EntityTypes.ZOMBIE_VILLAGER.create(world, EntitySpawnReason.COMMAND);
        if (zombie != null) {
            zombie.snapTo(OX + 52.5D, OY, z0, 0.0F, 0.0F);
            zombie.setNoAi(true);
            world.addFreshEntity(zombie);
            bodies.add(zombie);
            Exporter.bodyOfLattice(zombie, K);
            Mob cured = zombie.convertTo(EntityTypes.VILLAGER, net.minecraft.world.entity.ConversionParams.single(zombie, false, false), x -> { });
            if (cured != null) bodies.add(cured);
            check(cured != null && ofLattice(cured, K), "a cured 1/8 zombie villager is a 1/8 villager: " + desc(cured));
        }
    }

    /**
     * Two 1/8 villagers' birth looks for a free bed of their lattice (D437): their child's home is the 1/8 bed, a
     * lattice position; vanilla's search in the world found no bed for them, so they had no child.
     */
    private void villagerBed(ServerLevel world, LatticeWorld w) {
        double x = (BED_X + 0.5D) / 8.0D - 1.0D, z = (BED_Z + 0.5D) / 8.0D;
        Mob a = parent(world, EntityTypes.VILLAGER, x, z, K), b = parent(world, EntityTypes.VILLAGER, x + 0.2D, z, K);
        if (!(a instanceof net.minecraft.world.entity.npc.villager.Villager va) || !(b instanceof net.minecraft.world.entity.npc.villager.Villager vb)) {
            check(false, "two 1/8 villagers beside a 1/8 bed");
            return;
        }
        va.setOnGround(true);
        vb.setOnGround(true);
        int before = world.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new AABB(x - 3.0D, OY - 1.0D, z - 3.0D, x + 3.0D, OY + 3.0D, z + 3.0D)).size();
        ((gulliverblocks.mixin.VillagerMakeLoveInvokerR12L) new net.minecraft.world.entity.ai.behavior.VillagerMakeLove()).gb$r12lTryToGiveBirth(world, va, vb);
        net.minecraft.world.entity.npc.villager.Villager child = newest(world, net.minecraft.world.entity.npc.villager.Villager.class, x, z, e -> e.isBaby());
        if (child != null) bodies.add(child);
        java.util.Optional<net.minecraft.core.GlobalPos> home = child == null ? java.util.Optional.empty() : child.getBrain().getMemory(MemoryModuleType.HOME);
        LatticeWorld.At head = w.at(new Cell(K, BED_X + 1, BED_Y, BED_Z));
        boolean ok = child != null && ofLattice(child, K) && head != null && home.isPresent() && home.get().dimension().equals(head.level().dimension())
                && home.get().pos().equals(head.pos());
        check(ok, "two 1/8 villagers have their 1/8 child in a free 1/8 bed: its home is that bed (D437): child " + desc(child) + ", home "
                + home.map(Object::toString).orElse("none") + ", bed " + (head == null ? "?" : head.level().dimension().toString() + " " + head.pos())
                + " (" + before + " villagers before)");
    }

    /** A sheep's grazing ({@code EatBlockGoal}) run to the bite: start, then ticks until it ends. */
    private static void graze(Mob sheep) {
        net.minecraft.world.entity.ai.goal.EatBlockGoal goal = new net.minecraft.world.entity.ai.goal.EatBlockGoal(sheep);
        goal.start();
        for (int i = 0; i < 80 && goal.canContinueToUse(); i++) goal.tick();
    }

    private static boolean sheared(Mob sheep) {
        return sheep instanceof net.minecraft.world.entity.animal.sheep.Sheep s && s.isSheared();
    }

    private static void shear(Mob sheep) {
        if (sheep instanceof net.minecraft.world.entity.animal.sheep.Sheep s) s.setSheared(true);
    }

    /**
     * Grazing at the sheep's size (D435): a sheared 1/8 sheep on a normal grass block grazes without turning the whole
     * normal block to dirt; a sheared 1/8 sheep on a 1/8 grass block turns that 1/8 block to 1/8 dirt; a normal sheep
     * turns a normal grass block to dirt (vanilla). Each regrows its wool.
     */
    private void grazing(ServerLevel world, LatticeWorld w) {
        Mob onNormal = parent(world, EntityTypes.SHEEP, GRAZE_NORMAL.getX() + 0.5D, GRAZE_NORMAL.getZ() + 0.5D, K);
        Mob onFine = mob(world, EntityTypes.SHEEP, (GRASS_X + 0.5D) / 8.0D, (GRASS_Y + 1) / 8.0D, (GRASS_Z + 0.5D) / 8.0D, null);
        Mob normal = parent(world, EntityTypes.SHEEP, GRAZE_CONTROL.getX() + 0.5D, GRAZE_CONTROL.getZ() + 0.5D, 0);
        if (onNormal == null || onFine == null || normal == null) {
            check(false, "three sheep to graze");
            return;
        }
        Exporter.bodyOfLattice(onFine, K);
        onFine.refreshDimensions();
        for (Mob m : new Mob[]{onNormal, onFine, normal}) {
            shear(m);
            m.setOnGround(true);
            graze(m);
        }
        BlockState under = world.getBlockState(GRAZE_NORMAL);
        check(under.is(Blocks.GRASS_BLOCK) && !sheared(onNormal), "a 1/8 sheep grazing on a normal grass block leaves it grass (its bite is a 512th of it) and regrows its wool (D435): "
                + under + ", sheared " + sheared(onNormal));
        LatticeWorld.At fine = w.at(new Cell(K, GRASS_X, GRASS_Y, GRASS_Z));
        BlockState eaten = fine == null ? null : fine.level().getBlockState(fine.pos());
        BlockState worldUnder = world.getBlockState(new BlockPos(OX + 10, OY - 1, OZ + 36));
        check(eaten != null && eaten.is(Blocks.DIRT) && !sheared(onFine) && worldUnder.is(Blocks.STONE),
                "a 1/8 sheep grazing on a 1/8 grass block turns it to 1/8 dirt and regrows its wool (D435): " + eaten + ", sheared " + sheared(onFine)
                        + ", the normal block under it " + worldUnder);
        BlockState control = world.getBlockState(GRAZE_CONTROL);
        check(control.is(Blocks.DIRT) && !sheared(normal), "a normal sheep grazing on a normal grass block turns it to dirt (vanilla): " + control);
    }

    /** A pregnant 1/8 frog beside 1/8 water lays its spawn as a 1/8 block there (vanilla's behaviour in its frame, D434). */
    private void frogspawn(ServerLevel world, LatticeWorld w) {
        boolean placed = w.place(K, FROG_X + 1, FROG_Y - 1, FROG_Z, Blocks.WATER.defaultBlockState(), true) == null;
        Mob frog = mob(world, EntityTypes.FROG, (FROG_X + 0.5D) / 8.0D, FROG_Y / 8.0D, (FROG_Z + 0.5D) / 8.0D, null);
        if (frog == null || !placed) {
            check(false, "a 1/8 frog beside 1/8 water (frog " + frog + ", water placed " + placed + ")");
            return;
        }
        Exporter.bodyOfLattice(frog, K);
        frog.refreshDimensions();
        frog.setOnGround(true);
        frog.getBrain().setMemory(MemoryModuleType.IS_PREGNANT, net.minecraft.util.Unit.INSTANCE);
        frog.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(frog.blockPosition(), 1.0F, 0));
        net.minecraft.world.entity.ai.behavior.BehaviorControl<LivingEntity> lay = net.minecraft.world.entity.ai.behavior.TryLaySpawnOnFluidNearLand.create(Blocks.FROGSPAWN);
        lay.tryStart(world, frog, world.getGameTime());
        LatticeWorld.At spawn = w.at(new Cell(K, FROG_X + 1, FROG_Y, FROG_Z));
        BlockState s = spawn == null ? null : spawn.level().getBlockState(spawn.pos());
        boolean world0 = false;
        for (BlockPos p : BlockPos.betweenClosed(frog.blockPosition().offset(-2, -1, -2), frog.blockPosition().offset(2, 1, 2)))
            world0 |= world.getBlockState(p).is(Blocks.FROGSPAWN);
        check(s != null && s.is(Blocks.FROGSPAWN) && !world0, "a pregnant 1/8 frog lays a 1/8 frogspawn on the 1/8 water beside it (D434): " + s
                + (world0 ? ", and a normal one in the world" : ""));
    }

    /** A 1/8 cow in love looks for a partner within 8 of its own blocks (vanilla's 8, D434); a normal cow within 8 blocks. */
    private void partners(ServerLevel world) {
        double z0 = OZ + 32.5D;
        double[][] cases = {{K, 2.0D, 0}, {K, 0.5D, 1}, {0, 2.0D, 1}};
        String[] what = {"two 1/8 cows two blocks apart (16 of theirs) don't find each other", "two 1/8 cows half a block apart (4 of theirs) do",
                "two normal cows two blocks apart do"};
        for (int i = 0; i < cases.length; i++) {
            int k = (int) cases[i][0];
            double x = OX + 4.5D + 10.0D * i;
            Mob a = parent(world, EntityTypes.COW, x, z0, k), b = parent(world, EntityTypes.COW, x + cases[i][1], z0, k);
            if (!(a instanceof Animal pa) || b == null) continue;
            boolean found = new BreedGoal(pa, 1.0D).canUse();
            check(found == (cases[i][2] == 1), what[i] + " (D434): found " + found);
        }
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == 1) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == 40) {
                List<Animal> calves = world.getEntitiesOfClass(Animal.class, new AABB(CALF_AT).inflate(3.0D), e -> e.getType() == EntityTypes.COW && e.isBaby());
                boolean ok = !calves.isEmpty() && calves.stream().allMatch(c -> Exporter.home(c) == K);
                check(ok, "after the restart the 1/8 calf is still of lattice -3 (" + calves.size() + " calves, homes "
                        + calves.stream().map(c -> String.valueOf(Exporter.home(c))).toList() + ")");
                for (Animal c : calves) c.discard();
            } else if (tick == 50) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R12 life self-test verify step {} failed", tick, e);
            check(false, "verify step at tick " + tick + " threw " + e);
        }
    }
}
