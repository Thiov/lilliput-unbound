package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.life.BlockGoals;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.TurtleInvokerR13L;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarrotBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Round 13 life (part 37, {@code docs/status/R13-life.md}): animals eat food of their size or bigger (D515), turtles lay
 * eggs of their scale on their beach (D516), mobs that change blocks change blocks of their lattice (D517), a slime's
 * children appear at offsets of its size (D518). Each with a normal mob as vanilla's control and a case that must not
 * work. Everything but one walking turtle is driven and checked within one tick, its mobs gone at its end.
 */
public final class SelfTestR13Life implements SelfTestPart {
    private static final int K = -3;
    private static final double TINY = 0.125D;
    private static final int OX = SelfTestPart.origin(37), OY = 104, OZ = SelfTestPart.origin(37);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 60, OY + 8, OZ + 60);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final int FORCE = 21, BUILD = 23, RUN = 26, EGG_BY = 455, END = 460;
    private static final int HOMED = 226;
    /** The walking turtle's normal sand in the floor; another's home, without sand. */
    private static final BlockPos BEACH = new BlockPos(OX + 50, OY - 1, OZ + 50), FAR_HOME = new BlockPos(OX + 50, OY, OZ + 40);

    private final List<Entity> bodies = new ArrayList<>();
    private Turtle walker, homing;

    @Override
    public String name() {
        return "R13 life";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R13 life: " + what);
    }

    private static String f(double d) {
        return String.format(Locale.ROOT, "%.4f", d);
    }

    // ------------------------------------------------------------------ helpers

    private static void set(ServerLevel world, BlockPos p, BlockState s) {
        world.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    /** A 1/8 cell: the (dx, dy, dz)th of the normal cell at (x, OY, z) of the part. */
    private static Cell fine(int x, int z, int dx, int dy, int dz) {
        return new Cell(K, ((OX + x) << 3) + dx, (OY << 3) + dy, ((OZ + z) << 3) + dz);
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState s) {
        return w.place(c.k(), c.x(), c.y(), c.z(), s, true) == null;
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At at = w.at(c);
        return at == null ? AIR : at.level().getBlockState(at.pos());
    }

    private static Vec3 on(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new Vec3((c.x() + 0.5D) * s, c.y() * s, (c.z() + 0.5D) * s);
    }

    private <T extends Mob> T mob(ServerLevel world, EntityType<T> type, Vec3 at, int k) {
        T m = type.create(world, EntitySpawnReason.COMMAND);
        if (m == null) throw new IllegalStateException("no " + type);
        m.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        m.setNoAi(true);
        m.setPersistenceRequired();
        world.addFreshEntity(m);
        bodies.add(m);
        if (k != 0) {
            Exporter.bodyOfLattice(m, k);
            m.refreshDimensions();
        }
        m.setOnGround(true);
        return m;
    }

    private static Vec3 spot(double x, double z) {
        return new Vec3(OX + x, OY, OZ + z);
    }

    private static ItemStack at(Item item, int count, int k) {
        return ItemScale.with(new ItemStack(item, count), k);
    }

    /** The mob's own goal that walks to a block (rabbits, foxes and turtles laying eggs have one of interest). */
    private static WrappedGoal blockGoal(Mob mob, Class<?> kind) {
        for (WrappedGoal g : ((gulliverblocks.mixin.MobGoalsAccessorR13L) mob).gb$r13lGoals().getAvailableGoals())
            if (g.getGoal() instanceof MoveToBlockGoal && kind.isInstance(g.getGoal())) return g;
        throw new IllegalStateException("no block goal of " + mob);
    }

    /** Runs a goal as the goal selector does: check, start, two ticks at a time while it goes on, stop. Whether it began. */
    private static boolean drive(WrappedGoal g, int tries, int ticks) {
        boolean began = false;
        for (int i = 0; i < tries && !began; i++) began = g.canUse();
        if (!began) return false;
        g.start();
        for (int i = 0; i < ticks && (i == 0 || g.canContinueToUse()); i += 2) {
            g.tick();
            g.tick();
        }
        g.stop();
        return true;
    }

    // ------------------------------------------------------------------ phases

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == FORCE) {
                SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
            } else if (tick == BUILD) {
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int x = AREA.minX(); x < AREA.maxX(); x++)
                    for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                        for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
            } else if (tick == RUN) {
                step("feeding", () -> feeding(server, world));
                step("turtles", () -> turtles(world, w));
                step("rabbits", () -> rabbits(world, w));
                step("foxes", () -> foxes(world, w));
                step("snow golems", () -> golems(world, w));
                step("doors", () -> doors(world, w));
                step("endermen", () -> endermen(world, w));
                step("silverfish", () -> silverfish(world, w));
                step("slimes", () -> slimes(world));
                for (Entity e : bodies) if (!e.isRemoved()) e.discard();
                bodies.clear();
                walkers(world);
            } else if (tick > RUN && tick < END) {
                walked(world, w, tick);
            } else if (tick == END) {
                SelfTest.noViolations(w, AREA, "R13 life: the area is valid");
                SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
            }
        } catch (RuntimeException | LinkageError e) {
            GulliverBlocks.LOGGER.error("R13 life self-test step {} failed", tick, e);
            check(false, "step at tick " + tick + " threw " + e);
        }
    }

    private static void step(String what, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            GulliverBlocks.LOGGER.error("R13 life self-test: {} failed", what, e);
            check(false, what + " threw " + e);
        }
    }

    // ------------------------------------------------------------------ 1. feeding (D515)

    private static InteractionResult click(Mob e, ServerPlayer p) {
        //#if MC >= 26.1
        return e.interact(p, InteractionHand.MAIN_HAND, e.position());
        //#else
        //$$ return e.interact(p, InteractionHand.MAIN_HAND);
        //#endif
    }

    /**
     * Pieces of a dog's meat one click uses up: one; exactly two on NeoForge 26.1 and newer, a bug of NeoForge's own (its
     * patched {@code TamableAnimal.feed} calls {@code usePlayerItem} twice). When NeoForge fixes it this fails and says so.
     */
    //#if NEOFORGE && MC >= 26.1
    //$$ private static final int MEAT = 2;
    //#else
    private static final int MEAT = 1;
    //#endif

    /** Offers a stack of eight to a mob: how many it used up. A refusal (none) must swing no arm. */
    private static int offer(ServerPlayer p, Mob mob, Item food, int k) {
        ItemStack held = at(food, 8, k);
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.snapTo(mob.getX(), mob.getY(), mob.getZ() + 1.0D, 0.0F, 0.0F);
        InteractionResult r = click(mob, p);
        int left = p.getItemInHand(InteractionHand.MAIN_HAND).getCount();
        if (left == 8 && r != InteractionResult.PASS) throw new IllegalStateException("nothing used, but the click on " + mob + " answered " + r);
        return 8 - left;
    }

    private static String size(int k) {
        return k == 0 ? "normal" : k < 0 ? "1/" + (1 << -k) : (1 << k) + "x";
    }

    private void feeding(MinecraftServer server, ServerLevel world) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes("lilliput_unbound_r13l".getBytes()), "gb_r13l"), ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
            }
        };
        // love: cow's scale, wheat's scale, eats
        int[][] love = {{0, K, 0}, {0, 0, 1}, {0, 1, 1}, {K, K, 1}, {K, 0, 1}, {K, -2, 1}, {1, 0, 0}, {1, 1, 1}};
        for (int i = 0; i < love.length; i++) {
            int[] c = love[i];
            Animal cow = mob(world, EntityTypes.COW, spot(2.5D + 4 * i, 2.5D), c[0]);
            cow.setAge(0);
            int took = offer(p, cow, Items.WHEAT, c[1]);
            boolean want = c[2] == 1;
            check(took == c[2] && cow.isInLove() == want, "a " + size(c[0]) + " cow " + (want ? "falls in love with " : "refuses ") + size(c[1]) + " wheat (D515): used up " + took
                    + ", in love " + cow.isInLove());
        }
        // growing
        Animal calf = mob(world, EntityTypes.COW, spot(2.5D, 6.5D), 0), tinyCalf = mob(world, EntityTypes.COW, spot(6.5D, 6.5D), K);
        calf.setAge(-24000);
        tinyCalf.setAge(-24000);
        int crumb = offer(p, calf, Items.WHEAT, K);
        int after = calf.getAge();
        int meal = offer(p, calf, Items.WHEAT, 0), tinyMeal = offer(p, tinyCalf, Items.WHEAT, K);
        check(crumb == 0 && after == -24000 && meal == 1 && calf.getAge() > -24000 && tinyMeal == 1 && tinyCalf.getAge() > -24000,
                "a normal calf doesn't grow on 1/8 wheat, does on normal wheat; a 1/8 calf does on 1/8 wheat (D515): ages " + after + ", " + calf.getAge() + ", " + tinyCalf.getAge()
                        + "; used up " + crumb + ", " + meal + ", " + tinyMeal);
        // taming
        var wolf = mob(world, EntityTypes.WOLF, spot(10.5D, 6.5D), 0);
        var tinyWolf = mob(world, EntityTypes.WOLF, spot(14.5D, 6.5D), K);
        int splinter = offer(p, wolf, Items.BONE, K);
        boolean tamed = wolf.isTame();
        int bone = offer(p, wolf, Items.BONE, 0), tinyBone = offer(p, tinyWolf, Items.BONE, K);
        check(splinter == 0 && !tamed && bone == 1 && tinyBone == 1, "a normal wolf ignores a 1/8 bone and takes a normal one; a 1/8 wolf takes a 1/8 bone (D515): used up " + splinter + ", " + bone + ", " + tinyBone);
        // healing; a refused crumb doesn't make the dog sit or stand either
        TamableAnimal dog = mob(world, EntityTypes.WOLF, spot(18.5D, 6.5D), 0);
        dog.tame(p);
        dog.setOrderedToSit(false);
        dog.setHealth(2.0F);
        int scrap = offer(p, dog, Items.COOKED_BEEF, K);
        float sick = dog.getHealth();
        boolean sat = dog.isOrderedToSit();
        int steak = offer(p, dog, Items.COOKED_BEEF, 0);
        check(scrap == 0 && sick == 2.0F && !sat && steak == MEAT && dog.getHealth() > 2.0F, "a hurt normal dog isn't healed by (nor sits for) 1/8 beef, is healed by normal beef (D515): health "
                + sick + ", sitting " + sat + ", then " + dog.getHealth() + "; used up " + scrap + ", " + steak + " (want 0, " + MEAT + ")");
        // curing a zombie villager is feeding it an apple
        Mob zombie = mob(world, EntityTypes.ZOMBIE_VILLAGER, spot(22.5D, 6.5D), 0);
        zombie.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1000));
        int pip = offer(p, zombie, Items.GOLDEN_APPLE, K), apple = offer(p, zombie, Items.GOLDEN_APPLE, 0);
        check(pip == 0 && apple == 1, "a normal zombie villager isn't cured by a 1/8 golden apple, takes a normal one (D515): used up " + pip + ", " + apple);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    // ------------------------------------------------------------------ 2. turtles (D516)

    /** A turtle with an egg standing on its beach: its laying goal, driven to the end. Whether it began. */
    private boolean lay(ServerLevel world, Vec3 at, int k) {
        Turtle t = mob(world, EntityTypes.TURTLE, at, k);
        t.setHomePos(t.blockPosition());
        ((TurtleInvokerR13L) t).gb$r13lSetEgg(true);
        return drive(blockGoal(t, BlockGoals.OwnScaleOnly.class), 1, 260);
    }

    private static int eggs(ServerLevel world, LatticeWorld w, int k, BlockPos around, int r) {
        int n = 0;
        if (k == 0) {
            for (BlockPos p : BlockPos.betweenClosed(around.offset(-r, -1, -r), around.offset(r, 2, r))) if (world.getBlockState(p).is(Blocks.TURTLE_EGG)) n++;
            return n;
        }
        for (int x = (around.getX() - r) << 3; x < (around.getX() + r + 1) << 3; x++)
            for (int z = (around.getZ() - r) << 3; z < (around.getZ() + r + 1) << 3; z++)
                for (int y = OY << 3; y < (OY + 1) << 3; y++) if (state(w, new Cell(k, x, y, z)).is(Blocks.TURTLE_EGG)) n++;
        return n;
    }

    private void turtles(ServerLevel world, LatticeWorld w) {
        // on 1/8 sand: a floor of 3 x 3 sand cells on the normal stone
        boolean placed = true;
        for (int dx = 2; dx < 5; dx++) for (int dz = 2; dz < 5; dz++) placed &= put(w, fine(2, 12, dx, 0, dz), Blocks.SAND.defaultBlockState());
        BlockPos a = new BlockPos(OX + 2, OY, OZ + 12);
        boolean laid = lay(world, on(fine(2, 12, 3, 1, 3)), K);
        check(placed && laid && eggs(world, w, K, a, 1) == 1 && eggs(world, w, 0, a, 1) == 0, "a 1/8 turtle lays 1/8 eggs on 1/8 sand (D516): began " + laid + ", 1/8 eggs "
                + eggs(world, w, K, a, 1) + ", normal eggs " + eggs(world, w, 0, a, 1));
        // on normal sand
        BlockPos b = new BlockPos(OX + 10, OY, OZ + 12);
        set(world, b.below(), Blocks.SAND.defaultBlockState());
        laid = lay(world, Vec3.atBottomCenterOf(b), K);
        check(laid && eggs(world, w, K, b, 1) == 1 && eggs(world, w, 0, b, 1) == 0 && world.getBlockState(b.below()).is(Blocks.SAND),
                "a 1/8 turtle lays 1/8 eggs on normal sand (D516): began " + laid + ", 1/8 eggs " + eggs(world, w, K, b, 1) + ", normal eggs " + eggs(world, w, 0, b, 1));
        // no sand: nothing
        BlockPos c = new BlockPos(OX + 18, OY, OZ + 12);
        laid = lay(world, Vec3.atBottomCenterOf(c), K);
        check(!laid && eggs(world, w, K, c, 1) == 0 && eggs(world, w, 0, c, 1) == 0, "a 1/8 turtle on stone lays nothing (D516)");
        // too far: normal sand two blocks away is 16 of its blocks
        BlockPos far = new BlockPos(OX + 26, OY, OZ + 12);
        set(world, far.offset(3, -1, 0), Blocks.SAND.defaultBlockState());
        laid = lay(world, Vec3.atBottomCenterOf(far), K);
        check(!laid, "a 1/8 turtle doesn't lay on sand 20 of its blocks away (D516)");
        // vanilla's: a normal turtle on normal sand
        BlockPos d = new BlockPos(OX + 34, OY, OZ + 12);
        set(world, d.below(), Blocks.SAND.defaultBlockState());
        laid = lay(world, Vec3.atBottomCenterOf(d), 0);
        check(laid && eggs(world, w, 0, d, 1) == 1 && eggs(world, w, K, d, 1) == 0, "a normal turtle lays normal eggs on normal sand (vanilla): began " + laid);
        // a 2x turtle on a 2x sand block
        Cell big = new Cell(1, (OX + 42) >> 1, OY >> 1, (OZ + 12) >> 1);
        placed = put(w, big, Blocks.SAND.defaultBlockState());
        laid = lay(world, on(new Cell(1, big.x(), big.y() + 1, big.z())), 1);
        BlockState egg = state(w, new Cell(1, big.x(), big.y() + 1, big.z()));
        check(placed && laid && egg.is(Blocks.TURTLE_EGG), "a 2x turtle lays 2x eggs on 2x sand (D516): " + egg);
        // a turtle hatched in the lattice has its home in the world
        var nest = w.at(fine(2, 12, 3, 1, 3));
        ServerLevel level = nest.level();
        Turtle hatched = EntityTypes.TURTLE.create(level, EntitySpawnReason.COMMAND);
        hatched.setHomePos(nest.pos());
        hatched.snapTo(nest.pos().getX() + 0.5D, nest.pos().getY(), nest.pos().getZ() + 0.5D, 0.0F, 0.0F);
        level.addFreshEntity(hatched);
        Entity out = Exporter.exportedAs(hatched);
        if (out != null) bodies.add(out);
        BlockPos home = out instanceof Turtle t ? ((TurtleInvokerR13L) t).gb$r13lHome() : null;
        check(a.equals(home), "a turtle hatched from 1/8 eggs has its home at their place in the world (D516): " + home + ", want " + a);
    }

    /**
     * Two 1/8 turtles with an egg and their own AI (a turtle walks a third of its blocks a second): one starts 2 of its
     * blocks from its beach, a normal sand block, and lays there; the other starts 11 of its blocks from its home and
     * heads for it (for vanilla, in world units, it is at home already and looks no further).
     */
    private void walkers(ServerLevel world) {
        set(world, BEACH.below(), STONE); // sand falls
        set(world, BEACH, Blocks.SAND.defaultBlockState());
        walker = walking(world, Vec3.atBottomCenterOf(BEACH.above()).add(-0.75D, 0.0D, 0.0D), BEACH.above());
        homing = walking(world, Vec3.atBottomCenterOf(FAR_HOME).add(-1.4D, 0.0D, 0.0D), FAR_HOME);
        bodies.clear();
    }

    private Turtle walking(ServerLevel world, Vec3 at, BlockPos home) {
        Turtle t = mob(world, EntityTypes.TURTLE, at, K);
        t.setHomePos(home);
        ((TurtleInvokerR13L) t).gb$r13lSetEgg(true);
        t.setNoAi(false);
        return t;
    }

    private void walked(ServerLevel world, LatticeWorld w, int tick) {
        if (homing != null && tick >= HOMED) {
            double off = Vec3.atBottomCenterOf(FAR_HOME).distanceTo(homing.position());
            check(off < 1.2D, "a 1/8 turtle with an egg 11 of its blocks from home walks there (D516): " + f(off * 8.0D) + " of its blocks left after " + (HOMED - RUN) + " ticks");
            homing.discard();
            homing = null;
        }
        if (walker == null || walker.hasEgg() && tick < EGG_BY) return;
        BlockPos home = BEACH.above();
        check(!walker.hasEgg() && eggs(world, w, K, home, 2) == 1 && eggs(world, w, 0, home, 2) == 0 && world.getBlockState(BEACH).is(Blocks.SAND),
                "a 1/8 turtle walks to its normal beach, 2 of its blocks away, and lays 1/8 eggs there (D516): at tick " + tick + " it is at " + walker.position()
                        + ", has its egg " + walker.hasEgg() + ", 1/8 eggs " + eggs(world, w, K, home, 2) + ", normal eggs " + eggs(world, w, 0, home, 2));
        walker.discard();
        walker = null;
    }

    // ------------------------------------------------------------------ 3. mobs that change blocks (D517)

    private static int age(BlockState s) {
        return s.getBlock() instanceof CarrotBlock ? s.getValue(CropBlock.AGE) : -1;
    }

    private void rabbits(ServerLevel world, LatticeWorld w) {
        BlockState ripe = Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7);
        BlockPos a = new BlockPos(OX + 2, OY, OZ + 18), b = a.offset(8, 0, 0), c = a.offset(16, 0, 0), d = a.offset(24, 0, 0);
        for (BlockPos p : new BlockPos[]{a, b, c, d}) set(world, p.below(), Blocks.FARMLAND.defaultBlockState());
        set(world, a, ripe);
        set(world, c, ripe);
        set(world, d, ripe);
        boolean placed = put(w, fine(10, 18, 3, 0, 3), ripe);
        boolean began = drive(blockGoal(mob(world, EntityTypes.RABBIT, Vec3.atBottomCenterOf(a), K), MoveToBlockGoal.class), 1, 5);
        check(!began && age(world.getBlockState(a)) == 7, "a 1/8 rabbit leaves a normal carrot crop alone (D517): age " + age(world.getBlockState(a)));
        began = drive(blockGoal(mob(world, EntityTypes.RABBIT, on(fine(10, 18, 3, 0, 3)), K), MoveToBlockGoal.class), 1, 5);
        check(placed && began && age(state(w, fine(10, 18, 3, 0, 3))) == 6 && world.getBlockState(b.below()).is(Blocks.FARMLAND),
                "a 1/8 rabbit raids 1/8 carrots on normal farmland (D517): began " + began + ", age " + age(state(w, fine(10, 18, 3, 0, 3))));
        began = drive(blockGoal(mob(world, EntityTypes.RABBIT, Vec3.atBottomCenterOf(c), 0), MoveToBlockGoal.class), 1, 5);
        check(began && age(world.getBlockState(c)) == 6, "a normal rabbit raids normal carrots (vanilla): age " + age(world.getBlockState(c)));
        began = drive(blockGoal(mob(world, EntityTypes.RABBIT, Vec3.atBottomCenterOf(d), 1), MoveToBlockGoal.class), 1, 5);
        check(began && age(world.getBlockState(d)) == 6, "a 2x rabbit, whose frame has no crop, raids normal carrots as vanilla does (D517): age " + age(world.getBlockState(d)));
    }

    private static int berries(BlockState s) {
        return s.is(Blocks.SWEET_BERRY_BUSH) ? s.getValue(SweetBerryBushBlock.AGE) : -1;
    }

    private void foxes(ServerLevel world, LatticeWorld w) {
        BlockState ripe = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
        BlockState vine = Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, true);
        BlockPos a = new BlockPos(OX + 2, OY, OZ + 24), c = a.offset(24, 0, 0);
        for (BlockPos p : new BlockPos[]{a, c}) {
            set(world, p.below(), Blocks.GRASS_BLOCK.defaultBlockState());
            set(world, p, ripe);
        }
        Cell bush = fine(10, 24, 3, 0, 3), glow = fine(18, 24, 3, 0, 3);
        boolean placed = put(w, bush, ripe) & put(w, glow, vine);
        Mob fox = mob(world, EntityTypes.FOX, Vec3.atBottomCenterOf(a), K);
        boolean began = drive(blockGoal(fox, MoveToBlockGoal.class), 1, 60);
        check(!began && berries(world.getBlockState(a)) == 3 && fox.getMainHandItem().isEmpty(), "a 1/8 fox leaves a normal berry bush alone (D517): age " + berries(world.getBlockState(a)));
        fox = mob(world, EntityTypes.FOX, on(bush), K);
        began = drive(blockGoal(fox, MoveToBlockGoal.class), 1, 60);
        ItemStack mouth = fox.getMainHandItem();
        check(placed && began && berries(state(w, bush)) == 1 && mouth.is(Items.SWEET_BERRIES) && ItemScale.of(mouth) == K,
                "a 1/8 fox picks a 1/8 berry bush and has a 1/8 berry in its mouth (D517): age " + berries(state(w, bush)) + ", mouth " + mouth + " of " + size(ItemScale.of(mouth)));
        began = drive(blockGoal(mob(world, EntityTypes.FOX, on(glow), K), MoveToBlockGoal.class), 1, 60);
        check(began && state(w, glow).is(Blocks.CAVE_VINES) && !state(w, glow).getValue(BlockStateProperties.BERRIES), "a 1/8 fox picks 1/8 glow berries (D517): " + state(w, glow));
        fox = mob(world, EntityTypes.FOX, Vec3.atBottomCenterOf(c), 0);
        drive(blockGoal(fox, MoveToBlockGoal.class), 1, 60);
        check(berries(world.getBlockState(c)) == 1 && fox.getMainHandItem().is(Items.SWEET_BERRIES) && ItemScale.of(fox.getMainHandItem()) == 0,
                "a normal fox picks a normal berry bush (vanilla): age " + berries(world.getBlockState(c)));
        for (Entity e : world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(a).inflate(32.0D, 3.0D, 3.0D))) bodies.add(e);
    }

    private void golems(ServerLevel world, LatticeWorld w) {
        Cell feet = fine(2, 30, 3, 0, 3);
        SnowGolem golem = mob(world, EntityTypes.SNOW_GOLEM, on(feet), K);
        golem.aiStep();
        BlockPos cell = new BlockPos(OX + 2, OY, OZ + 30);
        check(state(w, feet).is(Blocks.SNOW) && !world.getBlockState(cell).is(Blocks.SNOW), "a 1/8 snow golem leaves 1/8 snow (D517): " + state(w, feet) + " in " + world.getBlockState(cell));
        SnowGolem normal = mob(world, EntityTypes.SNOW_GOLEM, spot(10.5D, 30.5D), 0);
        normal.aiStep();
        check(world.getBlockState(cell.offset(8, 0, 0)).is(Blocks.SNOW), "a normal snow golem leaves normal snow (vanilla): " + world.getBlockState(cell.offset(8, 0, 0)));
    }

    private static BlockState door(DoubleBlockHalf half) {
        return Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.HALF, half);
    }

    /** A zombie on its way to a point east of a door pushes against it: its door goal, driven to the end. Whether it began. */
    private static boolean breaks(Zombie zombie, double far) {
        zombie.setCanBreakDoors(true);
        Vec3 to = zombie.position().add(far, 0.0D, 0.0D);
        zombie.getNavigation().moveTo(to.x, to.y, to.z, 1.0D);
        zombie.horizontalCollision = true;
        return drive(new WrappedGoal(1, new BreakDoorGoal(zombie, d -> true)), 1, 260);
    }

    private void doors(ServerLevel world, LatticeWorld w) {
        BlockPos a = new BlockPos(OX + 4, OY, OZ + 36), c = a.offset(16, 0, 0);
        for (BlockPos p : new BlockPos[]{a, c}) {
            set(world, p, door(DoubleBlockHalf.LOWER));
            set(world, p.above(), door(DoubleBlockHalf.UPPER));
            for (int dz = 1; dz < 3; dz++) for (int dy = 0; dy < 2; dy++) {
                set(world, p.offset(0, dy, dz), STONE);
                set(world, p.offset(0, dy, -dz), STONE);
            }
        }
        Cell low = fine(12, 36, 3, 0, 3), up = fine(12, 36, 3, 1, 3);
        boolean placed = put(w, low, door(DoubleBlockHalf.LOWER)) & put(w, up, door(DoubleBlockHalf.UPPER));
        for (int dz : new int[]{1, 2, 4, 5}) for (int dy = 0; dy < 2; dy++) placed &= put(w, fine(12, 36, 3, dy, dz), STONE);
        boolean broke = breaks(mob(world, EntityTypes.ZOMBIE, Vec3.atBottomCenterOf(a), K), 0.4D);
        check(!broke && world.getBlockState(a).is(Blocks.OAK_DOOR) && world.getBlockState(a.above()).is(Blocks.OAK_DOOR), "a 1/8 zombie doesn't break a normal door (D517)");
        broke = breaks(mob(world, EntityTypes.ZOMBIE, on(fine(12, 36, 2, 0, 3)), K), 0.25D);
        check(placed && broke && !state(w, up).is(Blocks.OAK_DOOR) && !state(w, low).is(Blocks.OAK_DOOR), "a 1/8 zombie breaks a 1/8 door (D517): began " + broke + ", left "
                + state(w, low) + ", " + state(w, up));
        broke = breaks(mob(world, EntityTypes.ZOMBIE, Vec3.atBottomCenterOf(c.west()), 0), 2.0D);
        check(broke && !world.getBlockState(c).is(Blocks.OAK_DOOR), "a normal zombie breaks a normal door (vanilla)");
    }

    /** An enderman's two block goals, tried as often as it takes (they are chances); whether it carries a block after. */
    private static void handle(Enderman e, boolean wantsCarried, int ticks) {
        for (WrappedGoal g : ((gulliverblocks.mixin.MobGoalsAccessorR13L) e).gb$r13lGoals().getAvailableGoals()) {
            if (!(g.getGoal() instanceof BlockGoals.OwnScaleOnly)) continue;
            for (int i = 0; i < ticks && (e.getCarriedBlock() != null) != wantsCarried; i++) {
                if (!g.canUse()) continue;
                g.start();
                for (int j = 0; j < 100 && (e.getCarriedBlock() != null) != wantsCarried; j++) g.tick();
                g.stop();
            }
        }
    }

    private static int count(LatticeWorld w, int x, int z, Block block) {
        int n = 0;
        for (int dx = -8; dx < 16; dx++) for (int dz = -8; dz < 16; dz++) for (int dy = 0; dy < 4; dy++) if (state(w, fine(x, z, dx, dy, dz)).is(block)) n++;
        return n;
    }

    private void endermen(ServerLevel world, LatticeWorld w) {
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockPos a = new BlockPos(OX + 4, OY, OZ + 42), c = a.offset(24, 0, 0);
        for (BlockPos p : BlockPos.betweenClosed(a.offset(-2, -1, -2), a.offset(14, -1, 2))) set(world, p, dirt);
        for (BlockPos p : new BlockPos[]{a.east(), a.west(), a.north(), a.south(), c.east(), c.west(), c.north(), c.south()}) set(world, p, dirt);
        Enderman none = mob(world, EntityTypes.ENDERMAN, Vec3.atBottomCenterOf(a), K);
        handle(none, true, 400);
        boolean intact = world.getBlockState(a.below()).is(Blocks.DIRT);
        for (BlockPos p : new BlockPos[]{a.east(), a.west(), a.north(), a.south()}) intact &= world.getBlockState(p).is(Blocks.DIRT);
        check(none.getCarriedBlock() == null && intact, "a 1/8 enderman takes no normal block (D517): carries " + none.getCarriedBlock());
        for (int dx = 1; dx < 6; dx++) for (int dz = 1; dz < 6; dz++) if (dx != 3 || dz != 3) put(w, fine(14, 42, dx, 0, dz), dirt);
        int before = count(w, 14, 42, Blocks.DIRT);
        Enderman tiny = mob(world, EntityTypes.ENDERMAN, on(fine(14, 42, 3, 0, 3)), K);
        handle(tiny, true, 4000);
        BlockState carried = tiny.getCarriedBlock();
        int taken = before - count(w, 14, 42, Blocks.DIRT);
        check(carried != null && carried.is(Blocks.DIRT) && taken == 1 && world.getBlockState(a.offset(10, -1, 0)).is(Blocks.DIRT),
                "a 1/8 enderman takes a 1/8 dirt (D517): carries " + carried + ", " + taken + " of " + before + " gone");
        tiny.setCarriedBlock(Blocks.PUMPKIN.defaultBlockState());
        handle(tiny, false, 200000);
        check(tiny.getCarriedBlock() == null && count(w, 14, 42, Blocks.PUMPKIN) == 1, "... and puts its block down as a 1/8 one (D517): " + count(w, 14, 42, Blocks.PUMPKIN) + " 1/8 pumpkins");
        Enderman normal = mob(world, EntityTypes.ENDERMAN, Vec3.atBottomCenterOf(c), 0);
        handle(normal, true, 4000);
        int left = 0;
        for (BlockPos p : new BlockPos[]{c.east(), c.west(), c.north(), c.south()}) if (world.getBlockState(p).is(Blocks.DIRT)) left++;
        check(normal.getCarriedBlock() != null && left == 3, "a normal enderman takes a normal dirt (vanilla): carries " + normal.getCarriedBlock() + ", " + left + " of 4 left");
        for (Enderman e : new Enderman[]{tiny, normal}) e.setCarriedBlock(null);
    }

    private static boolean hides(Mob fish, int tries) {
        for (WrappedGoal g : ((gulliverblocks.mixin.MobGoalsAccessorR13L) fish).gb$r13lGoals().getAvailableGoals()) {
            if (!(g.getGoal() instanceof net.minecraft.world.entity.ai.goal.RandomStrollGoal)) continue;
            for (int i = 0; i < tries && !fish.isRemoved(); i++) {
                fish.getNavigation().stop();
                if (!g.canUse()) continue;
                g.start();
                g.stop();
            }
        }
        return fish.isRemoved();
    }

    private void silverfish(ServerLevel world, LatticeWorld w) {
        BlockPos a = new BlockPos(OX + 2, OY, OZ + 48), b = a.offset(8, 0, 0), c = a.offset(16, 0, 0);
        boolean hid = hides(mob(world, EntityTypes.SILVERFISH, Vec3.atBottomCenterOf(a), K), 400);
        check(!hid && world.getBlockState(a.below()).is(Blocks.STONE), "a 1/8 silverfish doesn't hide in a normal stone (D517): " + world.getBlockState(a.below()));
        for (int dx = 2; dx < 5; dx++) for (int dz = 2; dz < 5; dz++) if (dx != 3 || dz != 3) put(w, fine(10, 48, dx, 0, dz), STONE);
        hid = hides(mob(world, EntityTypes.SILVERFISH, on(fine(10, 48, 3, 0, 3)), K), 4000);
        int infested = count(w, 10, 48, Blocks.INFESTED_STONE);
        check(hid && infested == 1 && world.getBlockState(b.below()).is(Blocks.STONE), "a 1/8 silverfish hides in a 1/8 stone (D517): hid " + hid + ", 1/8 infested stones " + infested);
        hid = hides(mob(world, EntityTypes.SILVERFISH, Vec3.atBottomCenterOf(c), 0), 4000);
        check(hid && world.getBlockState(c.below()).is(Blocks.INFESTED_STONE), "a normal silverfish hides in a normal stone (vanilla): " + world.getBlockState(c.below()));
    }

    // ------------------------------------------------------------------ 4. slimes (D518)

    private void slimes(ServerLevel world) {
        int[] ks = {0, K};
        for (int i = 0; i < 2; i++) {
            double s = Math.scalb(1.0D, ks[i]);
            var slime = mob(world, EntityTypes.SLIME, spot(30.5D + 8 * i, 30.5D), ks[i]);
            slime.setSize(4, true);
            slime.refreshDimensions();
            Vec3 at = slime.position();
            //#if MC >= 1.20.5
            double side = slime.getBbWidth() / 4.0D;
            //#else
            //$$ double side = 0.5D * s;
            //#endif
            slime.setHealth(0.0F);
            slime.remove(Entity.RemovalReason.KILLED);
            bodies.remove(slime);
            List<Mob> kids = world.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(4.0D), e -> e.getType() == EntityTypes.SLIME && e != slime);
            bodies.addAll(kids);
            boolean all = kids.size() >= 2;
            StringBuilder sb = new StringBuilder();
            for (Mob kid : kids) {
                Vec3 d = kid.position().subtract(at).scale(1.0D / s);
                all &= Math.abs(d.y - 0.5D) < 1.0E-3D && Math.abs(Math.abs(d.x) - side / s) < 1.0E-3D && Math.abs(Math.abs(d.z) - side / s) < 1.0E-3D
                        && Math.abs(Bodies.size(kid) - s) < 1.0E-6D;
                sb.append("(").append(f(d.x)).append(", ").append(f(d.y)).append(", ").append(f(d.z)).append(") ");
            }
            check(all, "a " + size(ks[i]) + " slime's children appear half a block of its own above it, a quarter of its width aside (D518): in its blocks " + sb);
        }
    }

    // ------------------------------------------------------------------ verify

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == 1) {
                SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), true);
            } else if (tick == 40) {
                int n = eggs(world, w, K, BEACH.above(), 2), normal = eggs(world, w, 0, BEACH.above(), 2);
                check(n == 1 && normal == 0, "after the restart the walking turtle's 1/8 eggs still lie on the normal sand (" + n + ", normal " + normal + ")");
            } else if (tick == 50) {
                SelfTest.forceArea(world, AREA.minX(), AREA.minZ(), AREA.maxX(), AREA.maxZ(), false);
            }
        } catch (RuntimeException | LinkageError e) {
            GulliverBlocks.LOGGER.error("R13 life self-test verify step {} failed", tick, e);
            check(false, "verify step at tick " + tick + " threw " + e);
        }
    }
}
