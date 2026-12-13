package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.family.Contact;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
//#if MC >= 1.21.2
import net.minecraft.world.level.block.ShelfBlock;
//#else
//$$
//#endif
import net.minecraft.world.level.block.TurtleEggBlock;
//#if MC >= 1.20.5
import net.minecraft.world.level.block.VaultBlock;
//#endif
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
//#if MC >= 1.21.2
import net.minecraft.world.level.block.entity.ShelfBlockEntity;
//#else
//$$
//#endif
//#if MC >= 1.20.5
import net.minecraft.world.level.block.entity.vault.VaultState;
//#endif
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SculkSensorPhase;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Round 8, block families across scales (docs/status/R8-blocks.md, D385–D389; part index 29). Contact: a normal pig
 * landing on a 1/8 slime layer takes no fall damage, on a 1/8 honey layer less than on stone, on a 1/2 stalagmite tip
 * more (a 1/8 one is too small to impale it); slime of another scale slows a body walking on it and is what it bounces
 * off; a normal pig cracks 1/8 turtle eggs it lands on, lights 1/8 redstone ore and sets off a 1/8 sculk sensor it
 * steps on, tramples 1/8 farmland; a 1/8 lava cauldron burns only a pig reaching its content (its inside shape), not one
 * touching its rim. Insertion (D365/D366) for the blocks round 7 left untested: chiseled bookshelf, shelf (and a powered
 * shelf's hotbar swap), decorated pot, flower pot, composter, respawn anchor, beehive bottles, vault keys, campfire and
 * the lectern's "take book" button: each 1/8 block refuses a normal item and takes a 1/8 one; what it hands back is 1/8.
 */
public final class SelfTestR8Blocks implements SelfTestPart {
    private static final int K = -3;
    private static final int OX = SelfTestPart.origin(29), OY = 104, OZ = SelfTestPart.origin(29);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 36, OY + 4, OZ + 10);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();

    // insertion row (z + 2), one world cell each, the 1/8 block at (4, 0, 4)
    private static final int BOOKS = 2, SHELF = 4, SHELF_P = 6, POT = 8, FLOWER = 10, COMPOST = 12, ANCHOR = 14, HIVE = 16, VAULT = 18,
            CAMP = 20, LECTERN = 22;
    // contact row (z + 6)
    private static final BlockPos SLIME = new BlockPos(OX + 2, OY, OZ + 6), HONEY = new BlockPos(OX + 5, OY, OZ + 6),
            DRIP2 = new BlockPos(OX + 8, OY, OZ + 6), DRIP8 = new BlockPos(OX + 11, OY, OZ + 6), STONE_C = new BlockPos(OX + 14, OY, OZ + 6),
            EGGS = new BlockPos(OX + 17, OY, OZ + 6), ORE = new BlockPos(OX + 20, OY, OZ + 6), SENSOR = new BlockPos(OX + 23, OY, OZ + 6),
            FARM = new BlockPos(OX + 26, OY, OZ + 6), LAVA = new BlockPos(OX + 29, OY, OZ + 6);
    // lightning rods (D387): a weathered 1/8 rod, a 1/16 rod (paged lattice, only with minLattice <= -4)
    private static final BlockPos ROD8 = new BlockPos(OX + 32, OY, OZ + 2), ROD16 = new BlockPos(OX + 35, OY, OZ + 2);

    private static final int BUILD = 2, FINE = 3, USE = 5, BOLT = 12, PIGS = 20, ACT = 22, LAVA_PIGS = 24, CHECK = 40, END = 60;

    private ServerPlayer actor;
    private final List<Pig> pigs = new ArrayList<>();
    private Pig rim, content;

    @Override
    public String name() {
        return "R8 blocks";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R8 blocks: " + what);
    }

    private static Cell in(int k, BlockPos world, int dx, int dy, int dz) {
        int sh = -k;
        return new Cell(k, (world.getX() << sh) + dx, (world.getY() << sh) + dy, (world.getZ() << sh) + dz);
    }

    private static Cell fine(BlockPos world, int dx, int dy, int dz) {
        return in(K, world, dx, dy, dz);
    }

    private static BlockPos row(int dx) {
        return new BlockPos(OX + dx, OY, OZ + 2);
    }

    private static Cell block(int dx) {
        return fine(row(dx), 4, 0, 4);
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState state) {
        return w.place(c.k(), c.x(), c.y(), c.z(), state, true) == null;
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    private static <T> T be(LatticeWorld w, Cell c, Class<T> type) {
        LatticeWorld.At a = w.at(c);
        Object be = a == null ? null : a.level().getBlockEntity(a.pos());
        return type.isInstance(be) ? type.cast(be) : null;
    }

    private static LatticeBlockHitResult top(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new LatticeBlockHitResult(new Vec3((c.x() + 0.5D) * s, (c.y() + 1.0D) * s, (c.z() + 0.5D) * s), Direction.UP, c, false);
    }

    /** The north face (the default facing of shelves and bookshelves), the middle of its upper half. */
    private static LatticeBlockHitResult front(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new LatticeBlockHitResult(new Vec3((c.x() + 0.5D) * s, (c.y() + 0.75D) * s, c.z() * s), Direction.NORTH, c, false);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, Vec3 at) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r8b_" + name).getBytes()), "gb_r8b_" + name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault());
        p.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return p;
    }

    private ItemStack use(ItemStack held, LatticeBlockHitResult hit) {
        actor.setItemInHand(InteractionHand.MAIN_HAND, held);
        Hands.use(actor, InteractionHand.MAIN_HAND, hit);
        return actor.getMainHandItem();
    }

    private static ItemStack small(ItemStack s) {
        return ItemScale.with(s, K);
    }

    private static String at(ItemStack s) {
        return s + " at " + ItemScale.of(s);
    }

    /** One step: a crash fails this check, not the run. */
    private static void step(String what, Supplier<String> body) {
        try {
            String fail = body.get();
            check(fail == null, what + (fail == null ? "" : " (" + fail + ")"));
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R8 blocks self-test step '{}' failed", what, e);
            check(false, what + " threw " + e);
        }
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        try {
            if (tick == 1) {
                SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
            } else if (tick == BUILD) {
                build(world);
            } else if (tick == FINE) {
                fineContent(w);
            } else if (tick == USE) {
                actor = player(server, world, "actor", new Vec3(OX + 12.5D, OY, OZ + 3.5D));
                insertion(world, w);
            } else if (tick == BOLT) {
                bolt(world, w);
            } else if (tick == PIGS) {
                contactPigs(world);
            } else if (tick == ACT) {
                contact(world, w);
            } else if (tick == LAVA_PIGS) {
                lavaPigs(world);
            } else if (tick == CHECK) {
                later(world, w);
            } else if (tick == END) {
                for (Pig p : pigs) Bodies.setTestSize(p, null);
                pigs.clear();
                AABB box = new AABB(AREA.minX() - 4, AREA.minY() - 4, AREA.minZ() - 4, AREA.maxX() + 4, AREA.maxY() + 8, AREA.maxZ() + 4);
                for (Entity e : world.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
                if (actor != null) actor.discard();
                SelfTest.noViolations(w, AREA, "the R8 blocks area is a valid tree");
            }
        } catch (RuntimeException | LinkageError e) {
            gulliverblocks.GulliverBlocks.LOGGER.error("R8 blocks self-test step {} failed", tick, e);
            check(false, "step at tick " + tick + " threw " + e);
        }
    }

    private void build(ServerLevel world) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = AREA.minX(); x < AREA.maxX(); x++)
            for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
        for (BlockPos r : new BlockPos[]{ROD8, ROD16})
            for (int y = AREA.maxY(); y <= world.getMaxY(); y++) world.setBlock(m.set(r.getX(), y, r.getZ()), AIR, Block.UPDATE_CLIENTS);
    }

    private void fineContent(LatticeWorld w) {
        boolean ok = put(w, block(BOOKS), Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        //#if MC >= 1.21.2
        ok &= put(w, block(SHELF), Blocks.OAK_SHELF.defaultBlockState());
        ok &= put(w, block(SHELF_P), Blocks.OAK_SHELF.defaultBlockState());
        //#else
        //$$ // no shelves before 1.21.9: their two insertion steps use a jukebox and a cake (D452)
        //$$ ok &= put(w, block(SHELF), Blocks.JUKEBOX.defaultBlockState());
        //$$ ok &= put(w, block(SHELF_P), Blocks.CAKE.defaultBlockState());
        //#endif
        ok &= put(w, block(POT), Blocks.DECORATED_POT.defaultBlockState());
        ok &= put(w, block(FLOWER), Blocks.FLOWER_POT.defaultBlockState());
        ok &= put(w, block(COMPOST), Blocks.COMPOSTER.defaultBlockState());
        ok &= put(w, block(ANCHOR), Blocks.RESPAWN_ANCHOR.defaultBlockState());
        ok &= put(w, block(HIVE), Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5));
        ok &= put(w, block(CAMP), Blocks.CAMPFIRE.defaultBlockState());
        ok &= put(w, block(LECTERN), Blocks.LECTERN.defaultBlockState());
        // contact: a 1/8 layer under the pigs (4x4 cells around the world cell's middle)
        for (int dx = 2; dx <= 5; dx++)
            for (int dz = 2; dz <= 5; dz++) {
                ok &= put(w, fine(SLIME, dx, 0, dz), Blocks.SLIME_BLOCK.defaultBlockState());
                ok &= put(w, fine(HONEY, dx, 0, dz), Blocks.HONEY_BLOCK.defaultBlockState());
                ok &= put(w, fine(ORE, dx, 0, dz), Blocks.REDSTONE_ORE.defaultBlockState());
                ok &= put(w, fine(FARM, dx, 0, dz), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7));
            }
        ok &= put(w, fine(EGGS, 4, 0, 4), Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 4));
        ok &= put(w, fine(SENSOR, 4, 0, 4), Blocks.SCULK_SENSOR.defaultBlockState());
        BlockState tip = Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.UP)
                .setValue(PointedDripstoneBlock.THICKNESS, SpeleothemThickness.TIP);
        ok &= put(w, in(-1, DRIP2, 0, 0, 0), tip);
        ok &= put(w, fine(DRIP8, 4, 0, 4), tip);
        ok &= put(w, fine(LAVA, 4, 0, 4), Blocks.LAVA_CAULDRON.defaultBlockState());
        ok &= put(w, fine(ROD8, 4, 7, 4), Blocks.LIGHTNING_ROD.weathering().exposed().defaultBlockState());
        if (w.minLattice() <= -4) ok &= put(w, in(-4, ROD16, 8, 15, 8), Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState());
        check(ok, "place the 1/8 insertion blocks and contact blocks and the 1/2 stalagmite");
    }

    // ------------------------------------------------------------------ insertion (D365/D366)

    private void insertion(ServerLevel world, LatticeWorld w) {
        step("a 1/8 chiseled bookshelf refuses a normal book, takes a 1/8 one and gives it back at 1/8", () -> {
            Cell c = block(BOOKS);
            ItemStack h = use(new ItemStack(Items.BOOK), front(c));
            //#if MC >= 1.21.2
            if (state(w, c).getValue(ChiseledBookShelfBlock.SLOT_1_OCCUPIED) || !h.is(Items.BOOK)) return "took a normal book: " + state(w, c);
            //#else
            //$$ if (state(w, c).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.CHISELED_BOOKSHELF_SLOT_1_OCCUPIED) || !h.is(Items.BOOK))
            //$$     return "took a normal book: " + state(w, c);
            //#endif
            h = use(small(new ItemStack(Items.BOOK)), front(c));
            ChiseledBookShelfBlockEntity be = be(w, c, ChiseledBookShelfBlockEntity.class);
            //#if MC >= 1.21.2
            ItemStack inside = be == null ? ItemStack.EMPTY : be.getItems().get(1);
            //#else
            //$$ ItemStack inside = be == null ? ItemStack.EMPTY : be.getItem(1);
            //#endif
            if (!h.isEmpty() || !inside.is(Items.BOOK) || ItemScale.of(inside) != 0) return "1/8 book: hand " + h + ", inside " + inside;
            h = use(ItemStack.EMPTY, front(c));
            return h.is(Items.BOOK) && ItemScale.of(h) == K ? null : "taken back: " + at(h);
        });
        //#if MC >= 1.21.2
        step("a 1/8 shelf refuses a normal item and takes a 1/8 one", () -> {
            Cell c = block(SHELF);
            ItemStack h = use(new ItemStack(Items.APPLE), front(c));
            ShelfBlockEntity be = be(w, c, ShelfBlockEntity.class);
            if (be == null || !be.getItems().get(1).isEmpty() || !h.is(Items.APPLE)) return "normal apple: " + h + ", " + (be == null ? null : be.getItems());
            h = use(small(new ItemStack(Items.APPLE)), front(c));
            ItemStack inside = be.getItems().get(1);
            return h.isEmpty() && inside.is(Items.APPLE) && ItemScale.of(inside) == 0 ? null : "1/8 apple: hand " + h + ", inside " + inside;
        });
        step("a powered 1/8 shelf swaps a hotbar of 1/8 items, not one holding a normal item, and hands back 1/8 items", () -> {
            Cell c = block(SHELF_P);
            LatticeWorld.At a = w.at(c);
            if (a == null) return "no shelf";
            a.level().setBlock(a.pos(), a.level().getBlockState(a.pos()).setValue(ShelfBlock.POWERED, true), Block.UPDATE_CLIENTS);
            Inventory inv = actor.getInventory();
            inv.clearContent();
            // a single shelf swaps with hotbar slots 6 to 8
            inv.setSelectedSlot(6);
            inv.setItem(7, new ItemStack(Items.DIRT));
            use(small(new ItemStack(Items.STICK)), front(c));
            ShelfBlockEntity be = be(w, c, ShelfBlockEntity.class);
            if (be == null || !be.getItems().stream().allMatch(ItemStack::isEmpty)) return "swapped with a normal dirt in the hotbar: " + (be == null ? null : be.getItems());
            inv.setItem(7, small(new ItemStack(Items.DIRT)));
            use(small(new ItemStack(Items.STICK)), front(c));
            boolean took = be.getItems().stream().anyMatch(s -> s.is(Items.STICK) && ItemScale.of(s) == 0) && inv.getItem(6).isEmpty();
            if (!took) return "1/8 hotbar: shelf " + be.getItems() + ", hotbar " + inv.getItem(6) + ", " + inv.getItem(7);
            use(ItemStack.EMPTY, front(c));
            ItemStack back = inv.getItem(6);
            inv.setSelectedSlot(0);
            inv.clearContent();
            return back.is(Items.STICK) && ItemScale.of(back) == K ? null : "swapped back: " + at(back);
        });
        //#else
        //$$ step("a 1/8 jukebox refuses a normal disc and takes a 1/8 one", () -> {
        //$$     Cell c = block(SHELF);
        //$$     ItemStack h = use(new ItemStack(Items.MUSIC_DISC_13), front(c));
        //$$     net.minecraft.world.level.block.entity.JukeboxBlockEntity be = be(w, c, net.minecraft.world.level.block.entity.JukeboxBlockEntity.class);
        //$$     if (be == null || !be.getTheItem().isEmpty() || !h.is(Items.MUSIC_DISC_13)) return "normal disc: " + h + ", " + (be == null ? null : be.getTheItem());
        //$$     h = use(small(new ItemStack(Items.MUSIC_DISC_13)), front(c));
        //$$     ItemStack inside = be.getTheItem();
        //$$     return h.isEmpty() && inside.is(Items.MUSIC_DISC_13) && ItemScale.of(inside) == 0 ? null : "1/8 disc: hand " + h + ", inside " + inside;
        //$$ });
        //$$ step("a 1/8 cake refuses a normal candle and takes a 1/8 one", () -> {
        //$$     Cell c = block(SHELF_P);
        //$$     ItemStack h = use(new ItemStack(Items.CANDLE), top(c));
        //$$     if (!state(w, c).is(Blocks.CAKE) || !h.is(Items.CANDLE)) return "normal candle: " + h + ", " + state(w, c);
        //$$     h = use(small(new ItemStack(Items.CANDLE)), top(c));
        //$$     return h.isEmpty() && state(w, c).is(Blocks.CANDLE_CAKE) ? null : "1/8 candle: hand " + h + ", " + state(w, c);
        //$$ });
        //#endif
        //#if MC >= 1.20.5
        step("a 1/8 decorated pot refuses a normal item and takes a 1/8 one", () -> {
            Cell c = block(POT);
            ItemStack h = use(new ItemStack(Items.FLINT, 2), top(c));
            DecoratedPotBlockEntity be = be(w, c, DecoratedPotBlockEntity.class);
            if (be == null || !be.getTheItem().isEmpty() || h.getCount() != 2) return "normal flint: " + h + ", " + (be == null ? null : be.getTheItem());
            h = use(small(new ItemStack(Items.FLINT, 2)), top(c));
            ItemStack inside = be.getTheItem();
            return h.getCount() == 1 && ItemScale.of(h) == K && inside.is(Items.FLINT) && ItemScale.of(inside) == 0 ? null
                    : "1/8 flint: hand " + at(h) + ", inside " + inside;
        });
        //#else
        //$$ // decorated pots hold nothing before 1.20.3: the same law on a lava cauldron (D478)
        //$$ step("a 1/8 lava cauldron refuses a normal bucket and fills a 1/8 one", () -> {
        //$$     Cell c = block(POT);
        //$$     if (!put(w, c, Blocks.LAVA_CAULDRON.defaultBlockState())) return "no cauldron";
        //$$     ItemStack h = use(new ItemStack(Items.BUCKET), top(c));
        //$$     if (!state(w, c).is(Blocks.LAVA_CAULDRON) || !h.is(Items.BUCKET)) return "normal bucket: " + state(w, c) + ", " + h;
        //$$     h = use(small(new ItemStack(Items.BUCKET)), top(c));
        //$$     return state(w, c).is(Blocks.CAULDRON) && h.is(Items.LAVA_BUCKET) && ItemScale.of(h) == K ? null : "1/8 bucket: " + state(w, c) + ", " + at(h);
        //$$ });
        //#endif
        step("a 1/8 flower pot refuses a normal poppy, takes a 1/8 one and gives it back at 1/8", () -> {
            Cell c = block(FLOWER);
            ItemStack h = use(new ItemStack(Items.POPPY), top(c));
            if (!state(w, c).is(Blocks.FLOWER_POT) || !h.is(Items.POPPY)) return "normal poppy: " + state(w, c) + ", " + h;
            h = use(small(new ItemStack(Items.POPPY)), top(c));
            if (!state(w, c).is(Blocks.POTTED_POPPY) || !h.isEmpty()) return "1/8 poppy: " + state(w, c) + ", " + h;
            h = use(ItemStack.EMPTY, top(c));
            return state(w, c).is(Blocks.FLOWER_POT) && h.is(Items.POPPY) && ItemScale.of(h) == K ? null : "taken back: " + state(w, c) + ", " + at(h);
        });
        step("a 1/8 composter refuses a normal pumpkin pie and composts a 1/8 one", () -> {
            Cell c = block(COMPOST);
            ItemStack h = use(new ItemStack(Items.PUMPKIN_PIE), top(c));
            if (state(w, c).getValue(ComposterBlock.LEVEL) != 0 || h.getCount() != 1) return "normal pie: " + state(w, c) + ", " + h;
            h = use(small(new ItemStack(Items.PUMPKIN_PIE)), top(c));
            return state(w, c).getValue(ComposterBlock.LEVEL) == 1 && h.isEmpty() ? null : "1/8 pie: " + state(w, c) + ", " + h;
        });
        step("a 1/8 respawn anchor isn't charged by normal glowstone and is by 1/8 glowstone", () -> {
            Cell c = block(ANCHOR);
            // a refused block item acts through its own use (it may be placed as a block): only the charge is checked
            use(new ItemStack(Items.GLOWSTONE), top(c));
            if (state(w, c).getValue(RespawnAnchorBlock.CHARGE) != 0) return "normal glowstone charged it: " + state(w, c);
            ItemStack h = use(small(new ItemStack(Items.GLOWSTONE)), top(c));
            return state(w, c).getValue(RespawnAnchorBlock.CHARGE) == 1 && h.isEmpty() ? null : "1/8 glowstone: " + state(w, c) + ", " + h;
        });
        step("a full 1/8 beehive refuses a normal bottle and fills a 1/8 one with 1/8 honey", () -> {
            Cell c = block(HIVE);
            ItemStack h = use(new ItemStack(Items.GLASS_BOTTLE), top(c));
            if (state(w, c).getValue(BeehiveBlock.HONEY_LEVEL) != 5 || !h.is(Items.GLASS_BOTTLE)) return "normal bottle: " + state(w, c) + ", " + h;
            h = use(small(new ItemStack(Items.GLASS_BOTTLE)), top(c));
            return state(w, c).getValue(BeehiveBlock.HONEY_LEVEL) == 0 && h.is(Items.HONEY_BOTTLE) && ItemScale.of(h) == K ? null
                    : "1/8 bottle: " + state(w, c) + ", " + at(h);
        });
        //#if MC >= 1.20.5
        step("an active 1/8 vault refuses a normal trial key and takes a 1/8 one", () -> {
            Cell c = block(VAULT);
            if (!put(w, c, Blocks.VAULT.defaultBlockState().setValue(VaultBlock.STATE, VaultState.ACTIVE))) return "no vault";
            ItemStack h = use(new ItemStack(Items.TRIAL_KEY), top(c));
            if (h.getCount() != 1 || state(w, c).getValue(VaultBlock.STATE) != VaultState.ACTIVE) return "normal key: " + h + ", " + state(w, c);
            h = use(small(new ItemStack(Items.TRIAL_KEY)), top(c));
            return h.isEmpty() && state(w, c).getValue(VaultBlock.STATE) == VaultState.UNLOCKING ? null : "1/8 key: " + h + ", " + state(w, c);
        });
        //#else
        //$$ // no vaults before 1.21: the same law on a cauldron (D478)
        //$$ step("a full 1/8 water cauldron refuses a normal bottle and fills a 1/8 one", () -> {
        //$$     Cell c = block(VAULT);
        //$$     if (!put(w, c, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3))) return "no cauldron";
        //$$     ItemStack h = use(new ItemStack(Items.GLASS_BOTTLE), top(c));
        //$$     if (state(w, c).getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL) != 3 || !h.is(Items.GLASS_BOTTLE)) return "normal bottle: " + state(w, c) + ", " + h;
        //$$     h = use(small(new ItemStack(Items.GLASS_BOTTLE)), top(c));
        //$$     return state(w, c).getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL) == 2 && h.is(Items.POTION) && ItemScale.of(h) == K ? null
        //$$             : "1/8 bottle: " + state(w, c) + ", " + at(h);
        //$$ });
        //#endif
        step("a lit 1/8 campfire refuses normal beef and cooks 1/8 beef", () -> {
            Cell c = block(CAMP);
            ItemStack h = use(new ItemStack(Items.BEEF), top(c));
            CampfireBlockEntity be = be(w, c, CampfireBlockEntity.class);
            if (be == null || !be.getItems().stream().allMatch(ItemStack::isEmpty) || h.getCount() != 1) return "normal beef: " + h + ", " + (be == null ? null : be.getItems());
            h = use(small(new ItemStack(Items.BEEF)), top(c));
            boolean in = be.getItems().stream().anyMatch(s -> s.is(Items.BEEF) && ItemScale.of(s) == 0);
            return in && h.isEmpty() ? null : "1/8 beef: hand " + h + ", " + be.getItems();
        });
        step("a 1/8 lectern refuses a normal book, takes a 1/8 one and its take-book button hands it back at 1/8", () -> {
            Cell c = block(LECTERN);
            ItemStack h = use(new ItemStack(Items.WRITABLE_BOOK), top(c));
            if (state(w, c).getValue(LecternBlock.HAS_BOOK) || !h.is(Items.WRITABLE_BOOK)) return "normal book: " + state(w, c) + ", " + h;
            actor.closeContainer();
            h = use(small(new ItemStack(Items.WRITABLE_BOOK)), top(c));
            if (!state(w, c).getValue(LecternBlock.HAS_BOOK) || !h.isEmpty()) return "1/8 book: " + state(w, c) + ", " + h;
            // the menu as a framed empty-hand use opens it (ServerPlayer.openMenu needs a real channel on NeoForge)
            LatticeWorld.At a = w.at(c);
            net.minecraft.world.level.block.entity.LecternBlockEntity lbe = be(w, c, net.minecraft.world.level.block.entity.LecternBlockEntity.class);
            if (a == null || lbe == null) return "no lectern";
            LecternMenu[] menu = {null};
            gulliverblocks.family.Insertion.use(actor, InteractionHand.MAIN_HAND, a.level(), a.level().getBlockState(a.pos()), () -> {
                menu[0] = (LecternMenu) lbe.createMenu(1, actor.getInventory(), actor);
                return net.minecraft.world.InteractionResult.PASS;
            });
            if (menu[0] == null) return "no lectern menu";
            menu[0].clickMenuButton(actor, 3);
            ItemStack back = ItemStack.EMPTY;
            for (int i = 0; i < actor.getInventory().getContainerSize(); i++)
                if (actor.getInventory().getItem(i).is(Items.WRITABLE_BOOK)) back = actor.getInventory().getItem(i);
            actor.getInventory().clearContent();
            return !state(w, c).getValue(LecternBlock.HAS_BOOK) && ItemScale.of(back) == K ? null : "taken: " + state(w, c) + ", " + at(back);
        });
    }

    // ------------------------------------------------------------------ contact (D385, D386)

    private Pig pig(ServerLevel world, double x, double y, double z) {
        Pig p = EntityTypes.PIG.create(world, EntitySpawnReason.COMMAND);
        if (p == null) return null;
        p.snapTo(x, y, z, 0.0F, 0.0F);
        p.setNoAi(true);
        p.setOnGround(true);
        world.addFreshEntity(p);
        pigs.add(p);
        return p;
    }

    private Pig slimePig, honeyPig, drip2Pig, drip8Pig, stonePig, eggPig, orePig, sensorPig, farmPig;

    private void contactPigs(ServerLevel world) {
        double fine = 0.125D;
        slimePig = pig(world, SLIME.getX() + 0.5D, OY + fine, SLIME.getZ() + 0.5D);
        honeyPig = pig(world, HONEY.getX() + 0.5D, OY + fine, HONEY.getZ() + 0.5D);
        drip2Pig = pig(world, DRIP2.getX() + 0.25D, OY + 0.5D, DRIP2.getZ() + 0.25D);
        drip8Pig = pig(world, DRIP8.getX() + 0.5625D, OY + fine, DRIP8.getZ() + 0.5625D);
        stonePig = pig(world, STONE_C.getX() + 0.5D, OY, STONE_C.getZ() + 0.5D);
        eggPig = pig(world, EGGS.getX() + 0.5625D, OY + fine, EGGS.getZ() + 0.5625D);
        orePig = pig(world, ORE.getX() + 0.5D, OY + fine, ORE.getZ() + 0.5D);
        sensorPig = pig(world, SENSOR.getX() + 0.5625D, OY + 0.5D / 8.0D, SENSOR.getZ() + 0.5625D);
        farmPig = pig(world, FARM.getX() + 0.5D, OY + 0.9375D / 8.0D, FARM.getZ() + 0.5D);
    }

    /** A landing with a fall of {@code fd} blocks (vanilla's {@code checkFallDamage} turn on the ground). */
    private static void land(Pig p, double fd) {
        p.setOnGround(true);
        p.fallDistance = fd;
        //#if MC >= 1.21.2
        p.doCheckFallDamage(0.0D, 0.0D, 0.0D, true);
        //#else
        //$$ // 1.21.2's Entity.doCheckFallDamage: the supporting block, then the fall on the block under it
        //$$ gulliverblocks.mixin.EntityFallInvokerClassic f = (gulliverblocks.mixin.EntityFallInvokerClassic) p;
        //$$ f.gb$checkSupportingBlock(true, Vec3.ZERO);
        //$$ BlockPos on = p.getOnPosLegacy();
        //$$ f.gb$checkFallDamage(0.0D, true, p.level().getBlockState(on), on);
        //#endif
    }

    private static float lost(Pig p) {
        return p == null ? -1.0F : p.getMaxHealth() - p.getHealth();
    }

    private void contact(ServerLevel world, LatticeWorld w) {
        step("a normal pig landing on 1/8 slime takes no fall damage, on 1/8 honey less than on stone, on a 1/2 stalagmite more, on a 1/8 one as on stone", () -> {
            // 10 blocks: stone takes 7 of a pig's 10, honey a fifth of it (vanilla rounds a 5-block fall on honey to 0)
            for (Pig p : new Pig[]{slimePig, honeyPig, drip2Pig, drip8Pig, stonePig}) land(p, 10.0D);
            float s = lost(slimePig), h = lost(honeyPig), d2 = lost(drip2Pig), d8 = lost(drip8Pig), st = lost(stonePig);
            boolean ok = s == 0.0F && st > 0.0F && h > 0.0F && h < st && (d2 > st || drip2Pig.isDeadOrDying()) && d8 == st;
            return ok ? null : "lost: slime " + s + ", honey " + h + ", 1/2 tip " + d2 + ", 1/8 tip " + d8 + ", stone " + st;
        });
        step("slime of another scale slows a walking body and is the block it bounces off", () -> {
            slimePig.setOnGround(true);
            slimePig.setDeltaMovement(0.2D, 0.0D, 0.0D);
            Contact.slimeStep(slimePig);
            double vx = slimePig.getDeltaMovement().x;
            BlockState b = Contact.bounce(slimePig, STONE);
            BlockState n = Contact.bounce(stonePig, STONE);
            return Math.abs(vx - 0.08D) < 1.0E-6D && b.is(Blocks.SLIME_BLOCK) && n == STONE ? null : "vx " + vx + ", bounce " + b + ", on stone " + n;
        });
        step("a normal pig landing on 1/8 turtle eggs cracks them", () -> {
            for (int i = 0; i < 40 && state(w, fine(EGGS, 4, 0, 4)).is(Blocks.TURTLE_EGG) && state(w, fine(EGGS, 4, 0, 4)).getValue(TurtleEggBlock.EGGS) == 4; i++) {
                eggPig.heal(20.0F);
                land(eggPig, 1.0D);
            }
            BlockState e = state(w, fine(EGGS, 4, 0, 4));
            return !e.is(Blocks.TURTLE_EGG) || e.getValue(TurtleEggBlock.EGGS) < 4 ? null : "eggs " + e;
        });
        step("a normal pig stepping on 1/8 redstone ore lights it", () -> {
            orePig.setOnGround(true);
            Contact.stepOn(orePig);
            BlockState o = state(w, fine(ORE, 3, 0, 3));
            return o.getBlock() instanceof RedStoneOreBlock && o.getValue(RedStoneOreBlock.LIT) ? null : "ore " + o;
        });
        // a normal pig stepping on a 1/8 sculk sensor sends it a vibration (checked when it has arrived)
        sensorPig.setOnGround(true);
        Contact.stepOn(sensorPig);
        step("a normal pig landing on 1/8 farmland tramples it", () -> {
            for (int i = 0; i < 10 && state(w, fine(FARM, 3, 0, 3)).is(Blocks.FARMLAND); i++) Contact.fallOn(farmPig, 3.0D);
            BlockState f = state(w, fine(FARM, 3, 0, 3));
            return f.is(Blocks.DIRT) ? null : "farmland " + f;
        });
    }

    private void lavaPigs(ServerLevel world) {
        // two 1/64 pigs in the middle of the 1/8 lava cauldron's cell: one in its lava (4/16 to 15/16 of the cell), the other
        // above the lava inside the rim, in the cell but out of the cauldron's inside shape (walls and lava)
        double x = LAVA.getX() + 0.5625D, z = LAVA.getZ() + 0.5625D;
        rim = pig(world, x, OY + 0.125D * 15.3D / 16.0D, z);
        content = pig(world, x, OY + 0.125D * 0.5D, z);
        for (Pig p : new Pig[]{rim, content}) {
            if (p == null) continue;
            Bodies.setTestSize(p, 1.0D / 64.0D);
            p.refreshDimensions();
            p.snapTo(x, p.getY(), z, 0.0F, 0.0F);
        }
    }

    private void bolt(ServerLevel world, LatticeWorld w) {
        step("thunder near a weathered 1/8 rod aims at the world cell above it", () -> {
            java.util.Optional<BlockPos> t = ((gulliverblocks.mixin.family.ServerLevelRodInvokerR7B) world).gb$r7bFindLightningRod(ROD8.offset(0, 0, 3));
            return t.isPresent() && t.get().equals(ROD8.above()) ? null : "target " + t;
        });
        net.minecraft.world.entity.LightningBolt b = EntityTypes.LIGHTNING_BOLT.create(world, EntitySpawnReason.COMMAND);
        if (b != null) {
            b.snapTo(Vec3.atBottomCenterOf(ROD8.above()));
            world.addFreshEntity(b);
        }
        if (w.minLattice() <= -4) step("thunder finds a 1/16 rod of a paged lattice and its bolt strikes it", () -> {
            java.util.Optional<BlockPos> t = ((gulliverblocks.mixin.family.ServerLevelRodInvokerR7B) world).gb$r7bFindLightningRod(ROD16.offset(0, 0, 3));
            gulliverblocks.family.Targets.strike(world, ROD16);
            BlockState r = state(w, in(-4, ROD16, 8, 15, 8));
            return t.isPresent() && t.get().equals(ROD16.above()) && r.getBlock() instanceof net.minecraft.world.level.block.LightningRodBlock
                    && r.getValue(net.minecraft.world.level.block.LightningRodBlock.POWERED) ? null : "target " + t + ", rod " + r;
        });
    }

    private void later(ServerLevel world, LatticeWorld w) {
        BlockState rod = state(w, fine(ROD8, 4, 7, 4));
        check(rod.is(Blocks.LIGHTNING_ROD.weathering().unaffected()), "a bolt striking a weathered 1/8 rod cleans its copper at its lattice (" + rod + ")");
        BlockState s = state(w, fine(SENSOR, 4, 0, 4));
        check(s.getBlock() instanceof SculkSensorBlock && s.getValue(SculkSensorBlock.PHASE) != SculkSensorPhase.INACTIVE,
                "... and the 1/8 sculk sensor is set off (" + s + ")");
        boolean rimBurns = rim == null || rim.isOnFire() || rim.getHealth() < rim.getMaxHealth();
        boolean contentBurns = content != null && (content.isOnFire() || content.getHealth() < content.getMaxHealth());
        check(!rimBurns && contentBurns, "a 1/8 lava cauldron burns a 1/64 pig in its lava, not one above the lava inside its rim (its inside shape) (above "
                + (rim == null ? null : rim.getHealth() + " fire " + rim.getRemainingFireTicks()) + ", content "
                + (content == null ? null : content.getHealth() + " fire " + content.getRemainingFireTicks()) + ")");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
    }
}
