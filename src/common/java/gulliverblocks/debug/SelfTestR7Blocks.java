package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.family.Targets;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.Exporter;
import gulliverblocks.mixin.family.EntityStuckAccessorR7B;
import gulliverblocks.mixin.family.ServerLevelRodInvokerR7B;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Round 7, block families across scales (docs/status/R7-blocks.md, D365–D369; part index 25). Right-click insertion
 * keeps scale: a 1/8 jukebox refuses a normal disc and takes a 1/8 one (stored without the component), which comes back
 * out as a 1/8 disc; a 1/8 water bucket empties into a 1/8 cauldron and leaves a 1/8 bucket, a normal one is refused; a
 * 1/8 cake feeds a 1/8 body a whole slice and a normal body 1/512 of one. Contact across scales: a normal pig isn't
 * pricked by a 1/8 cactus (Gulliver's prick-proof ratio 4) but by a 1/2 one, a 1/8 pig by a normal cactus; a normal
 * pig on 1/8 magma burns; a 1/8 cobweb holds a 1/8 pig, not a normal one; a normal cobweb holds a 1/8 pig. A 1/8 dirt
 * placed on a grass block takes the place of the short grass on it. A compass used on a 1/8 lodestone points at its
 * world cell and keeps it; thunder finds a 1/8 lightning rod and strikes it; a 1/8 hopper minecart takes a 1/8 item
 * entity, not a normal one.
 */
public final class SelfTestR7Blocks implements SelfTestPart {
    private static final int K = -3;
    private static final int OX = SelfTestPart.origin(25), OY = 104, OZ = SelfTestPart.origin(25);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 32, OY + 4, OZ + 10);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState(),
            SAND = Blocks.SAND.defaultBlockState();

    // insertion row
    private static final BlockPos JUKE = new BlockPos(OX + 2, OY, OZ + 2), CAUL = new BlockPos(OX + 5, OY, OZ + 2),
            CAUL_N = new BlockPos(OX + 8, OY, OZ + 2), CAKE = new BlockPos(OX + 11, OY, OZ + 2), LODE = new BlockPos(OX + 14, OY, OZ + 2),
            GRASS = new BlockPos(OX + 17, OY, OZ + 2), ROD = new BlockPos(OX + 20, OY, OZ + 2);
    // contact row
    private static final BlockPos CAC8 = new BlockPos(OX + 2, OY, OZ + 6), CAC2 = new BlockPos(OX + 6, OY, OZ + 6),
            CAC1 = new BlockPos(OX + 10, OY, OZ + 6), MAGMA = new BlockPos(OX + 14, OY, OZ + 6), WEB8N = new BlockPos(OX + 18, OY, OZ + 6),
            WEB8T = new BlockPos(OX + 22, OY, OZ + 6), WEB1 = new BlockPos(OX + 26, OY, OZ + 6);

    private static final int BUILD = 2, FINE = 3, USE = 5, LATER = 12, PIGS = 20, CONTACT = 48, END = 60;

    private ServerPlayer actor, tinyEater, normalEater;
    private final List<Pig> pigs = new ArrayList<>();
    private Pig cac8, cac2, cac1, magma, web8n, web8t, web1;

    @Override
    public String name() {
        return "R7 blocks";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R7 blocks: " + what);
    }

    /** Cell (dx, dy, dz) of lattice k inside a world cell. */
    private static Cell in(int k, BlockPos world, int dx, int dy, int dz) {
        int sh = -k;
        return new Cell(k, (world.getX() << sh) + dx, (world.getY() << sh) + dy, (world.getZ() << sh) + dz);
    }

    private static Cell fine(BlockPos world, int dx, int dy, int dz) {
        return in(K, world, dx, dy, dz);
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState state) {
        return w.place(c.k(), c.x(), c.y(), c.z(), state, true) == null;
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    private static LatticeBlockHitResult top(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new LatticeBlockHitResult(new Vec3((c.x() + 0.5D) * s, (c.y() + 1.0D) * s, (c.z() + 0.5D) * s), Direction.UP, c, false);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, Vec3 at) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r7b_" + name).getBytes()), "gb_r7b_" + name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault());
        p.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return p;
    }

    private void use(ServerPlayer p, ItemStack held, Cell c) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        Hands.use(p, InteractionHand.MAIN_HAND, top(c));
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            placeStep(server, world, w, tick);
        } catch (RuntimeException | LinkageError e) {
            // a failure here is this part's, not the whole run's
            gulliverblocks.GulliverBlocks.LOGGER.error("R7 blocks self-test step {} failed", tick, e);
            check(false, "step at tick " + tick + " threw " + e);
        }
    }

    private void placeStep(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        } else if (tick == BUILD) {
            build(world);
        } else if (tick == FINE) {
            fineContent(w);
        } else if (tick == USE) {
            insertion(server, world, w);
        } else if (tick == LATER) {
            later(world, w);
        } else if (tick == PIGS) {
            pigs(world);
        } else if (tick == CONTACT) {
            contact(world, w);
        } else if (tick == END) {
            for (Pig p : pigs) Bodies.setTestSize(p, null);
            pigs.clear();
            for (ServerPlayer p : new ServerPlayer[]{actor, tinyEater, normalEater}) if (p != null) Bodies.setTestSize(p, null);
            AABB box = new AABB(AREA.minX() - 4, AREA.minY() - 4, AREA.minZ() - 4, AREA.maxX() + 4, AREA.maxY() + 8, AREA.maxZ() + 4);
            for (Entity e : world.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            SelfTest.noViolations(w, AREA, "the R7 blocks area is a valid tree");
        }
    }

    private void build(ServerLevel world) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = AREA.minX(); x < AREA.maxX(); x++)
            for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
        // the lightning rod's column is open to the sky
        for (int y = AREA.maxY(); y <= world.getMaxY(); y++) world.setBlock(m.set(ROD.getX(), y, ROD.getZ()), AIR, Block.UPDATE_CLIENTS);
        world.setBlock(GRASS.below(), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(GRASS, Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_ALL);
        // the sand is the floor layer: stone under it, or it falls and the cacti break
        for (BlockPos c : new BlockPos[]{CAC8, CAC2, CAC1}) {
            world.setBlock(c.below(2), STONE, Block.UPDATE_CLIENTS);
            world.setBlock(c.below(), SAND, Block.UPDATE_ALL);
        }
        world.setBlock(CAC1, Blocks.CACTUS.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(WEB1, Blocks.COBWEB.defaultBlockState(), Block.UPDATE_ALL);
    }

    private void fineContent(LatticeWorld w) {
        boolean ok = put(w, fine(JUKE, 4, 0, 4), Blocks.JUKEBOX.defaultBlockState());
        ok &= put(w, fine(CAUL, 4, 0, 4), Blocks.CAULDRON.defaultBlockState());
        ok &= put(w, fine(CAUL_N, 4, 0, 4), Blocks.CAULDRON.defaultBlockState());
        ok &= put(w, fine(CAKE, 4, 0, 4), Blocks.CAKE.defaultBlockState());
        ok &= put(w, fine(LODE, 3, 0, 3), Blocks.LODESTONE.defaultBlockState());
        ok &= put(w, fine(ROD, 4, 7, 4), Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState());
        ok &= put(w, fine(CAC8, 7, 0, 3), Blocks.CACTUS.defaultBlockState());
        ok &= put(w, in(-1, CAC2, 1, 0, 0), Blocks.CACTUS.defaultBlockState());
        for (int dx = 3; dx <= 4; dx++) for (int dz = 3; dz <= 4; dz++) ok &= put(w, fine(MAGMA, dx, 0, dz), Blocks.MAGMA_BLOCK.defaultBlockState());
        ok &= put(w, fine(WEB8N, 3, 0, 3), Blocks.COBWEB.defaultBlockState());
        ok &= put(w, fine(WEB8T, 3, 0, 3), Blocks.COBWEB.defaultBlockState());
        check(ok, "place the 1/8 jukebox, cauldrons, cake, lodestone, lightning rod, cactus, magma and cobwebs and the 1/2 cactus");
    }

    // ------------------------------------------------------------------ insertion (D365-D367), placing (D369), lodestones

    private void insertion(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        actor = player(server, world, "actor", new Vec3(OX + 6.5D, OY, OZ + 4.5D));
        // the jukebox: a normal disc is refused, a 1/8 disc goes in without its component and comes back out at 1/8
        Cell juke = fine(JUKE, 4, 0, 4);
        use(actor, new ItemStack(Items.MUSIC_DISC_CAT), juke);
        BlockState j = state(w, juke);
        ItemStack kept = actor.getMainHandItem();
        check(j.is(Blocks.JUKEBOX) && !j.getValue(JukeboxBlock.HAS_RECORD) && kept.is(Items.MUSIC_DISC_CAT) && ItemScale.of(kept) == 0,
                "a 1/8 jukebox refuses a normal disc (" + j + ", hand " + kept + ")");
        use(actor, ItemScale.with(new ItemStack(Items.MUSIC_DISC_CAT), K), juke);
        j = state(w, juke);
        LatticeWorld.At ja = w.at(juke);
        ItemStack inside = ja != null && ja.level().getBlockEntity(ja.pos()) instanceof JukeboxBlockEntity be ? be.getTheItem() : ItemStack.EMPTY;
        check(j.is(Blocks.JUKEBOX) && j.getValue(JukeboxBlock.HAS_RECORD) && actor.getMainHandItem().isEmpty()
                        && inside.is(Items.MUSIC_DISC_CAT) && ItemScale.of(inside) == 0,
                "a 1/8 jukebox takes a 1/8 disc and keeps it without the scale component (" + j + ", inside " + inside + ", hand "
                        + actor.getMainHandItem() + ")");
        use(actor, ItemStack.EMPTY, juke);
        BlockState after = state(w, juke);
        check(after.is(Blocks.JUKEBOX) && !after.getValue(JukeboxBlock.HAS_RECORD), "the empty hand takes the disc out of the 1/8 jukebox (" + after + ")");

        // the cauldron: a 1/8 water bucket fills a 1/8 cauldron and leaves a 1/8 bucket; a normal one is refused
        Cell caul = fine(CAUL, 4, 0, 4);
        use(actor, ItemScale.with(new ItemStack(Items.WATER_BUCKET), K), caul);
        BlockState c = state(w, caul);
        ItemStack bucket = actor.getMainHandItem();
        check(c.is(Blocks.WATER_CAULDRON) && c.getValue(LayeredCauldronBlock.LEVEL) == 3 && bucket.is(Items.BUCKET) && ItemScale.of(bucket) == K,
                "a 1/8 water bucket fills a 1/8 cauldron and leaves a 1/8 bucket (" + c + ", hand " + bucket + " at " + ItemScale.of(bucket) + ")");
        Cell caulN = fine(CAUL_N, 4, 0, 4);
        use(actor, new ItemStack(Items.WATER_BUCKET), caulN);
        c = state(w, caulN);
        check(c.is(Blocks.CAULDRON) && actor.getMainHandItem().is(Items.WATER_BUCKET) && ItemScale.of(actor.getMainHandItem()) == 0,
                "a 1/8 cauldron refuses a normal water bucket (" + c + ", hand " + actor.getMainHandItem() + ")");

        // the cake: a whole slice for a 1/8 body, 1/512 of one for a normal body
        Cell cake = fine(CAKE, 4, 0, 4);
        tinyEater = player(server, world, "tiny", new Vec3(OX + 11.5D, OY, OZ + 3.0D));
        Bodies.setTestSize(tinyEater, 0.125D);
        normalEater = player(server, world, "normal", new Vec3(OX + 11.5D, OY, OZ + 4.0D));
        for (ServerPlayer p : new ServerPlayer[]{tinyEater, normalEater}) {
            p.getFoodData().setFoodLevel(10);
            p.getFoodData().setSaturation(0.0F);
            use(p, ItemStack.EMPTY, cake);
        }
        int tinyFood = tinyEater.getFoodData().getFoodLevel(), normalFood = normalEater.getFoodData().getFoodLevel();
        float tinySat = tinyEater.getFoodData().getSaturationLevel(), normalSat = normalEater.getFoodData().getSaturationLevel();
        BlockState ck = state(w, cake);
        check(ck.is(Blocks.CAKE) && ck.getValue(CakeBlock.BITES) == 2 && tinyFood == 12 && Math.abs(tinySat - 0.4F) < 1.0E-3F,
                "a 1/8 body eats a whole slice of a 1/8 cake (food " + tinyFood + ", saturation " + tinySat + ", " + ck + ")");
        check(normalFood <= 11 && normalFood >= 10 && normalSat > 0.0F && normalSat < 0.01F,
                "a normal body gets 1/512 of a slice from a 1/8 cake (food " + normalFood + ", saturation " + normalSat + ")");

        // placing: a 1/8 dirt on a grass block takes the place of the short grass standing on it
        ItemStack dirt = ItemScale.with(new ItemStack(Items.DIRT, 4), K);
        actor.setItemInHand(InteractionHand.MAIN_HAND, dirt);
        Hands.use(actor, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(new Vec3(GRASS.getX() + 0.5D, OY, GRASS.getZ() + 0.5D),
                Direction.UP, new Cell(0, GRASS.getX(), GRASS.getY() - 1, GRASS.getZ()), false));
        BlockState placed = state(w, fine(GRASS, 4, 0, 4));
        check(placed.is(Blocks.DIRT) && !world.getBlockState(GRASS).is(Blocks.SHORT_GRASS) && actor.getMainHandItem().getCount() == 3,
                "a 1/8 dirt placed on a grass block replaces the short grass there (" + placed + ", world " + world.getBlockState(GRASS)
                        + ", hand " + actor.getMainHandItem() + ")");

        // lodestones: a compass used on a 1/8 lodestone points at its world cell and keeps the target
        use(actor, new ItemStack(Items.COMPASS), fine(LODE, 3, 0, 3));
        LodestoneTracker t = actor.getMainHandItem().get(DataComponents.LODESTONE_TRACKER);
        boolean at = t != null && t.target().isPresent() && t.target().get().dimension() == world.dimension() && t.target().get().pos().equals(LODE);
        check(at, "a compass used on a 1/8 lodestone points at its world cell (" + (t == null ? null : t.target()) + ")");
        check(t != null && t.tick(world).target().isPresent(), "... and keeps the target on its tick (the world cell holds a 1/8 lodestone)");
    }

    private void later(ServerLevel world, LatticeWorld w) {
        List<ItemEntity> discs = world.getEntitiesOfClass(ItemEntity.class, new AABB(JUKE).inflate(3.0D), e -> e.getItem().is(Items.MUSIC_DISC_CAT));
        check(discs.size() == 1 && ItemScale.of(discs.get(0).getItem()) == K,
                "the disc comes out of the 1/8 jukebox as a 1/8 disc (" + discs.stream().map(e -> e.getItem() + " at " + ItemScale.of(e.getItem())).toList() + ")");
        discs.forEach(Entity::discard);

        // lightning: thunder near a 1/8 rod finds it (within 128 1/8-blocks) and the bolt's strike powers it
        Optional<BlockPos> target = ((ServerLevelRodInvokerR7B) world).gb$r7bFindLightningRod(new BlockPos(ROD.getX() + 3, OY, ROD.getZ()));
        check(target.isPresent() && target.get().equals(ROD.above()), "thunder near a 1/8 lightning rod aims at the world cell above it (" + target + ")");
        Targets.strike(world, ROD);
        BlockState rod = state(w, fine(ROD, 4, 7, 4));
        check(rod.getBlock() instanceof LightningRodBlock && rod.getValue(LightningRodBlock.POWERED),
                "a bolt striking the world cell powers the 1/8 lightning rod (" + rod + ")");

        // a 1/8 hopper minecart takes a 1/8 item entity, not a normal one
        MinecartHopper cart = EntityTypes.HOPPER_MINECART.create(world, EntitySpawnReason.COMMAND);
        if (cart == null) {
            check(false, "a hopper minecart");
            return;
        }
        cart.addTag(Exporter.HOME + K);
        Vec3 c = Vec3.atCenterOf(ROD).add(4.0D, 0.0D, 0.0D);
        ItemEntity normal = new ItemEntity(world, c.x, c.y, c.z, new ItemStack(Items.DIRT));
        ItemEntity small = new ItemEntity(world, c.x, c.y, c.z, ItemScale.with(new ItemStack(Items.COBBLESTONE), K));
        boolean tookNormal = HopperBlockEntity.addItem(cart, normal);
        boolean tookSmall = HopperBlockEntity.addItem(cart, small);
        ItemStack held = cart.getItem(0);
        check(!tookNormal && tookSmall && held.is(Items.COBBLESTONE) && ItemScale.of(held) == 0,
                "a 1/8 hopper minecart takes a 1/8 item entity (kept without the component), not a normal one (" + tookNormal + ", " + tookSmall
                        + ", " + held + ")");
        cart.discard();
    }

    // ------------------------------------------------------------------ contact (D368)

    private Pig pig(ServerLevel world, double x, double y, double z, boolean tiny) {
        Pig p = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        if (p == null) return null;
        if (tiny) {
            Bodies.setTestSize(p, 0.125D);
            p.refreshDimensions();
        }
        p.snapTo(x, y, z, 0.0F, 0.0F);
        p.setNoAi(true);
        p.setOnGround(true);
        world.addFreshEntity(p);
        pigs.add(p);
        return p;
    }

    private void pigs(ServerLevel world) {
        cac8 = pig(world, CAC8.getX() + 1.445D, OY, CAC8.getZ() + 0.4375D, false);
        cac2 = pig(world, CAC2.getX() + 1.445D, OY, CAC2.getZ() + 0.25D, false);
        cac1 = pig(world, CAC1.getX() + 1.05325D, OY, CAC1.getZ() + 0.5D, true);
        magma = pig(world, MAGMA.getX() + 0.5D, OY + 0.125D, MAGMA.getZ() + 0.5D, false);
        web8n = pig(world, WEB8N.getX() + 0.5D, OY, WEB8N.getZ() + 0.5D, false);
        web8t = pig(world, WEB8T.getX() + 3.5D / 8.0D, OY, WEB8T.getZ() + 3.5D / 8.0D, true);
        web1 = pig(world, WEB1.getX() + 0.5D, OY, WEB1.getZ() + 0.5D, true);
    }

    private static boolean hurt(Pig p) {
        return p != null && p.getHealth() < p.getMaxHealth();
    }

    private static boolean stuck(Pig p) {
        return p != null && ((EntityStuckAccessorR7B) p).gb$r7bStuck().lengthSqr() > 1.0E-7D;
    }

    private static String hp(Pig p) {
        return p == null ? "no pig" : p.getHealth() + "/" + p.getMaxHealth();
    }

    private void contact(ServerLevel world, LatticeWorld w) {
        check(world.getBlockState(CAC1).is(Blocks.CACTUS) && state(w, in(-1, CAC2, 1, 0, 0)).is(Blocks.CACTUS) && state(w, fine(CAC8, 7, 0, 3)).is(Blocks.CACTUS),
                "the normal, 1/2 and 1/8 cacti still stand");
        check(cac8 != null && !hurt(cac8), "a normal pig isn't pricked by a 1/8 cactus (8 times its size: prick-proof) (" + hp(cac8) + ")");
        check(hurt(cac2), "a normal pig is pricked by a 1/2 cactus (" + hp(cac2) + ")");
        check(hurt(cac1), "a 1/8 pig is pricked by a normal cactus (" + hp(cac1) + ")");
        check(hurt(magma), "a normal pig standing on 1/8 magma burns (" + hp(magma) + ")");
        check(web8n != null && !stuck(web8n), "a 1/8 cobweb doesn't hold a normal pig");
        check(stuck(web8t), "a 1/8 cobweb holds a 1/8 pig");
        check(stuck(web1), "a normal cobweb holds a 1/8 pig");
    }

    // ------------------------------------------------------------------ after the restart

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            verifyStep(world, w, tick);
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R7 blocks self-test verify step {} failed", tick, e);
            check(false, "verify step at tick " + tick + " threw " + e);
        }
    }

    private void verifyStep(ServerLevel world, LatticeWorld w, int tick) {
        // starts at tick 20: forcing chunks at tick 0 disturbs P5's tick-1 export checks (SESSION_PROMPT gotchas)
        if (tick == 20) {
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        } else if (tick == 30) {
            BlockState dirt = state(w, fine(GRASS, 4, 0, 4));
            BlockState c = state(w, fine(CAUL, 4, 0, 4));
            check(dirt.is(Blocks.DIRT) && c.is(Blocks.WATER_CAULDRON),
                    "after the restart the 1/8 dirt stands where the short grass was and the 1/8 cauldron holds water (" + dirt + ", " + c + ")");
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
        }
    }
}
