package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.item.Boundary;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.EntityItems;
import gulliverblocks.matter.Exporter;
import gulliverblocks.matter.Hanging;
import gulliverblocks.matter.ItemUse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * Round 6 items that make entities (D340-D344), part index 22: boats and chest boats at the item's scale (a 1/8 body's
 * 1/8 boat on 1/8 water and on normal water), entity-placing items in their own lattice (1/8 carts on 1/8 rails; a
 * 1/8 cart refused on a normal rail, a normal cart refused on a 1/8 rail), drops at the home lattice (boat, cart, chest
 * boat and its contents), the container rule of chest boats, hanging things that stay on their lattice wall (1/8 frame
 * and painting, also on a normal wall), end crystal power, 1/8 cow loot, map colours of scaled builds; after the
 * restart the boat and the hanging things are still there at their size.
 */
public final class SelfTestEntitiesR6 implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(22), OY = 104, OZ = SelfTestPart.origin(22);
    private static final int K = -3;
    private static final BlockPos FINE_POOL = new BlockPos(OX + 2, OY, OZ + 2), POOL = new BlockPos(OX + 6, OY, OZ + 2);
    private static final BlockPos BIG_POOL = new BlockPos(OX + 11, OY, OZ + 2), RAIL = new BlockPos(OX + 18, OY, OZ + 2);
    private static final BlockPos WALL = new BlockPos(OX + 30, OY, OZ + 2);
    private static final Cell FINE_RAIL = fine(14, 0, 2), FRAME_WALL = fine(22, 0, 2), PAINTING_WALL = fine(26, 1, 2);
    private static final Cell OBSIDIAN = fine(42, 0, 2), DIRT = new Cell(K, OBSIDIAN.x() + 2, OBSIDIAN.y() + 1, OBSIDIAN.z()); // at the crystal's height: the obsidian shields what is beside it
    private static final BlockPos FAR_DIRT = new BlockPos(OX + 44, OY, OZ + 3);

    private ServerPlayer tiny, normal;
    private int ranAt = -1;

    /** Whether the entities of every chunk of the area are loaded and ticking. */
    private static boolean ready(ServerLevel world) {
        for (int x = OX - 2; x <= OX + 48 + 15; x += 16)
            for (int z = OZ - 2; z <= OZ + 10 + 15; z += 16)
                if (!world.areEntitiesActuallyLoadedAndTicking(new net.minecraft.world.level.ChunkPos(Math.min(x, OX + 48) >> 4, Math.min(z, OZ + 10) >> 4)))
                    return false;
        return true;
    }
    private Entity fineBoat, waterBoat, cart, chestBoat, frame, painting, wallFrame, wallPainting, crystal;

    @Override
    public String name() {
        return "R6 entities";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R6 entities: " + what);
    }

    private static Cell fine(int dx, int dy, int dz) {
        return new Cell(K, ((OX + dx) << 3) + 4, (OY << 3) + dy, ((OZ + dz) << 3) + 4);
    }

    private static Vec3 face(Cell c, Direction d) {
        double s = Math.scalb(1.0D, c.k());
        return new Vec3((c.x() + 0.5D + 0.5D * d.getStepX()) * s, (c.y() + 0.5D + 0.5D * d.getStepY()) * s, (c.z() + 0.5D + 0.5D * d.getStepZ()) * s);
    }

    private static LatticeBlockHitResult hit(Cell c, Direction d) {
        return new LatticeBlockHitResult(face(c, d), d, c, false);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name) {
        ServerPlayer p = new ServerPlayer(server, world, new GameProfile(UUID.nameUUIDFromBytes(("lilliput_unbound_r6e_" + name).getBytes()), "gb_r6e_" + name), ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
            }
        };
        p.setPos(OX + 0.5D, OY, OZ + 0.5D);
        return p;
    }

    private static ItemStack at(Item item, int k) {
        return ItemScale.with(new ItemStack(item), k);
    }

    /** Puts the player's eye at {@code eye}, looking straight down. */
    /** What fills the spot where the normal boat should appear (vanilla refuses it when anything collides there). */
    private static String inTheWay(ServerLevel world) {
        AABB spot = new AABB(BIG_POOL.getX() + 0.5D, OY + 0.8D, BIG_POOL.getZ() + 0.5D, BIG_POOL.getX() + 0.5D, OY + 1.5D, BIG_POOL.getZ() + 0.5D).inflate(0.7D, 0.0D, 0.7D);
        StringBuilder out = new StringBuilder("in the way: ");
        for (Entity e : world.getEntities((Entity) null, spot.inflate(0.5D))) out.append(e).append(' ').append(e.getBoundingBox()).append("; ");
        for (int dy = 0; dy <= 2; dy++)
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos at = BIG_POOL.offset(dx, dy, dz);
                    if (!world.getBlockState(at).getCollisionShape(world, at).isEmpty() && spot.intersects(new AABB(at))) out.append(world.getBlockState(at)).append(" at ").append(at).append("; ");
                }
        return out.append("player ").append(world.getFluidState(BIG_POOL)).toString();
    }

    private static void lookDown(ServerPlayer p, Vec3 eye) {
        p.refreshDimensions();
        p.setPos(eye.x, eye.y - p.getEyeHeight(), eye.z);
        p.setYRot(0.0F);
        p.setXRot(90.0F);
    }

    private static <T extends Entity> List<T> near(ServerLevel world, Class<T> type, BlockPos at, double r) {
        return world.getEntitiesOfClass(type, new AABB(at).inflate(r));
    }

    private static <T extends Entity> List<T> near(ServerLevel world, Class<T> type, Vec3 at, double r) {
        return world.getEntitiesOfClass(type, new AABB(at, at).inflate(r));
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        // starts at tick 20: forcing chunks at tick 0 disturbs P5's tick-1 export checks (SESSION_PROMPT gotchas)
        if (tick == 20) {
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 48, OZ + 10, true);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = OX - 2; x <= OX + 48; x++)
                for (int z = OZ - 2; z <= OZ + 8; z++)
                    for (int y = OY - 1; y <= OY + 4; y++)
                        world.setBlock(m.set(x, y, z), y == OY - 1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            ring(world, FINE_POOL, 1);
            ring(world, POOL, 1);
            world.setBlock(POOL, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            ring(world, BIG_POOL, 2);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) world.setBlock(BIG_POOL.offset(dx, 0, dz), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(RAIL, Blocks.RAIL.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(WALL, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            world.setBlock(FAR_DIRT, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            tiny = player(server, world, "tiny");
            normal = player(server, world, "normal");
        } else if (tick == 21) {
            boolean ok = true;
            int x0 = FINE_POOL.getX() << 3, z0 = FINE_POOL.getZ() << 3;
            for (int x = 0; x < 8; x++)
                for (int z = 0; z < 8; z++) ok &= w.place(K, x0 + x, OY << 3, z0 + z, Blocks.WATER.defaultBlockState(), false) == null;
            ok &= w.place(K, FINE_RAIL.x(), FINE_RAIL.y(), FINE_RAIL.z(), Blocks.RAIL.defaultBlockState(), false) == null;
            ok &= w.place(K, FRAME_WALL.x(), FRAME_WALL.y(), FRAME_WALL.z(), Blocks.STONE.defaultBlockState(), false) == null;
            ok &= w.place(K, PAINTING_WALL.x(), PAINTING_WALL.y(), PAINTING_WALL.z(), Blocks.STONE.defaultBlockState(), false) == null;
            ok &= w.place(K, OBSIDIAN.x(), OBSIDIAN.y(), OBSIDIAN.z(), Blocks.OBSIDIAN.defaultBlockState(), false) == null;
            ok &= w.place(K, DIRT.x(), DIRT.y(), DIRT.z(), Blocks.DIRT.defaultBlockState(), false) == null;
            check(ok, "place the 1/8 pool, rail, walls, obsidian and dirt");
            SelfTest.settle(w);
        } else if (ranAt < 0 && tick >= 30 && tick <= 60 && (ready(world) || tick == 60)) {
            // the stations look up what they made: the forced chunks' entities must be loaded (on a loaded machine
            // that can take longer than ten ticks; the lookups then found nothing)
            ranAt = tick;
            Bodies.setTestSize(tiny, 0.125D);
            boats(world);
            carts(world, w);
            hanging(world);
            crystalPlaced(world);
            loot(world);
            maps(world);
        } else if (ranAt >= 0 && tick == ranAt + 4) {
            broken(world);
            crystalPower(world, w);
        } else if (tick == 235) {
            stillHanging(world, "after 200 ticks");
            Bodies.setTestSize(tiny, null);
            for (ItemEntity e : world.getEntitiesOfClass(ItemEntity.class, new AABB(OX - 4, OY - 2, OZ - 4, OX + 50, OY + 8, OZ + 10))) e.discard();
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 48, OZ + 10, false);
        }
    }

    private static void ring(ServerLevel world, BlockPos center, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                if (Math.abs(dx) == r || Math.abs(dz) == r) world.setBlock(center.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ boats (D340)

    private void boats(ServerLevel world) {
        ItemStack boat = at(Items.OAK_BOAT, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, boat);
        lookDown(tiny, new Vec3(FINE_POOL.getX() + 0.5D, OY + 0.45D, FINE_POOL.getZ() + 0.5D));
        InteractionResult r = ItemUse.use(tiny, boat, InteractionHand.MAIN_HAND);
        List<AbstractBoat> a = near(world, AbstractBoat.class, FINE_POOL, 0.6D);
        fineBoat = a.size() == 1 ? a.get(0) : null;
        check(r != null && r.consumesAction() && fineBoat != null && EntityItems.home(fineBoat) == K && tiny.getMainHandItem().isEmpty(),
                "a 1/8 body's 1/8 boat item on 1/8 water places one 1/8 boat (" + r + ", " + a + ")");
        if (fineBoat != null) check(Math.abs(fineBoat.getBbWidth() - 1.375D / 8.0D) < 1.0E-3D && fineBoat.getY() < OY + 0.3D,
                "it is a 1/8 boat on the 1/8 water (width " + fineBoat.getBbWidth() + ", y " + (fineBoat.getY() - OY) + ")");

        boat = at(Items.OAK_BOAT, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, boat);
        lookDown(tiny, new Vec3(POOL.getX() + 0.5D, OY + 1.35D, POOL.getZ() + 0.5D));
        r = ItemUse.use(tiny, boat, InteractionHand.MAIN_HAND);
        List<AbstractBoat> b = near(world, AbstractBoat.class, POOL, 0.6D);
        waterBoat = b.size() == 1 ? b.get(0) : null;
        check(r != null && r.consumesAction() && waterBoat != null && EntityItems.home(waterBoat) == K && tiny.getMainHandItem().isEmpty(),
                "a 1/8 body's 1/8 boat item on normal water places one 1/8 boat (" + r + ", " + b + ")");

        ItemStack normalBoat = new ItemStack(Items.OAK_BOAT);
        normal.setItemInHand(InteractionHand.MAIN_HAND, normalBoat);
        lookDown(normal, new Vec3(BIG_POOL.getX() + 0.5D, OY + 2.62D, BIG_POOL.getZ() + 0.5D));
        boolean vanilla = ItemUse.use(normal, normalBoat, InteractionHand.MAIN_HAND) == null;
        InteractionResult v = normalBoat.use(world, normal, InteractionHand.MAIN_HAND);
        List<AbstractBoat> c = near(world, AbstractBoat.class, BIG_POOL, 1.2D);
        check(vanilla && v.consumesAction() && c.size() == 1 && EntityItems.home(c.get(0)) == 0 && Math.abs(c.get(0).getBbWidth() - 1.375D) < 1.0E-3D,
                "a normal body's normal boat is vanilla's (" + vanilla + ", " + v + ", " + c + (v.consumesAction() ? "" : "; " + inTheWay(world)) + ")");
        c.forEach(Entity::discard);

        // a 1/8 chest boat holds 1/8 items only, stored without the scale (12.3, D341)
        AbstractChestBoat chest = (AbstractChestBoat) EntityTypes.OAK_CHEST_BOAT.create(world, EntitySpawnReason.COMMAND);
        chest.snapTo(OX + 34.5D, OY, OZ + 2.5D, 0.0F, 0.0F);
        chest.addTag(Exporter.HOME + K);
        world.addFreshEntity(chest);
        chestBoat = chest;
        ChestMenu menu = ChestMenu.threeRows(1, normal.getInventory(), chest);
        Slot slot = menu.getSlot(0);
        boolean rule = Boundary.latticeOf(chest) == K && !slot.mayPlace(new ItemStack(Items.DIAMOND)) && slot.mayPlace(at(Items.DIAMOND, K));
        slot.set(at(Items.DIAMOND, K));
        check(rule && ItemScale.of(chest.getItem(0)) == 0 && chest.getItem(0).is(Items.DIAMOND) && ItemScale.of(slot.getItem()) == K,
                "a 1/8 chest boat takes 1/8 items only and keeps them unstamped (" + rule + ", " + chest.getItem(0) + ")");
    }

    // ------------------------------------------------------------------ carts (D340)

    private void carts(ServerLevel world, LatticeWorld w) {
        ItemStack fineCart = at(Items.MINECART, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, fineCart);
        lookDown(tiny, face(FINE_RAIL, Direction.UP).add(0.0D, 0.3D, 0.0D));
        InteractionResult r = ItemUse.useOn(tiny, InteractionHand.MAIN_HAND, hit(FINE_RAIL, Direction.UP));
        Vec3 railAt = face(FINE_RAIL, Direction.DOWN);
        List<AbstractMinecart> a = near(world, AbstractMinecart.class, railAt, 0.4D);
        cart = a.size() == 1 ? a.get(0) : null;
        check(r.consumesAction() && cart != null && EntityItems.home(cart) == K && Math.abs(cart.getBbWidth() - 0.98D / 8.0D) < 1.0E-3D,
                "a 1/8 minecart on a 1/8 rail is a 1/8 cart (" + r + ", " + a + ")");

        ItemStack onNormal = at(Items.MINECART, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, onNormal);
        lookDown(tiny, new Vec3(RAIL.getX() + 0.5D, OY + 0.45D, RAIL.getZ() + 0.5D));
        r = ItemUse.onWorldBlock(tiny, InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(RAIL.getX() + 0.5D, OY + 0.125D, RAIL.getZ() + 0.5D), Direction.UP, RAIL, false));
        check(!r.consumesAction() && onNormal.getCount() == 1 && near(world, AbstractMinecart.class, RAIL, 1.0D).isEmpty(),
                "a 1/8 minecart on a normal rail is refused and kept (a cart needs a rail of its scale; " + r + ")");

        ItemStack normalCart = new ItemStack(Items.MINECART);
        normal.setItemInHand(InteractionHand.MAIN_HAND, normalCart);
        lookDown(normal, face(FINE_RAIL, Direction.UP).add(0.0D, 1.5D, 0.0D));
        r = ItemUse.useOn(normal, InteractionHand.MAIN_HAND, hit(FINE_RAIL, Direction.UP));
        check(!r.consumesAction() && normalCart.getCount() == 1 && near(world, AbstractMinecart.class, railAt, 1.0D).size() == 1,
                "a normal minecart on a 1/8 rail is refused instead of becoming a 1/8 cart (" + r + ")");
    }

    // ------------------------------------------------------------------ hanging things (D342)

    private void hanging(ServerLevel world) {
        ItemStack f = at(Items.ITEM_FRAME, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, f);
        lookDown(tiny, face(FRAME_WALL, Direction.NORTH).add(0.0D, 0.2D, -0.1D));
        InteractionResult r = ItemUse.useOn(tiny, InteractionHand.MAIN_HAND, hit(FRAME_WALL, Direction.NORTH));
        frame = one(near(world, ItemFrame.class, face(FRAME_WALL, Direction.NORTH), 0.3D));
        check(r.consumesAction() && frame != null && EntityItems.home(frame) == K, "a 1/8 item frame hangs on a 1/8 wall (" + r + ")");

        ItemStack p = at(Items.PAINTING, K);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, p);
        lookDown(tiny, face(PAINTING_WALL, Direction.NORTH).add(0.0D, 0.2D, -0.1D));
        r = ItemUse.useOn(tiny, InteractionHand.MAIN_HAND, hit(PAINTING_WALL, Direction.NORTH));
        painting = one(near(world, Painting.class, face(PAINTING_WALL, Direction.NORTH), 0.3D));
        check(r.consumesAction() && painting != null && EntityItems.home(painting) == K, "a 1/8 painting hangs on a 1/8 wall (" + r + ")");

        // on a normal wall, which the 1/8 frame sees as covers of stone
        Vec3 north = new Vec3(WALL.getX() + 0.5D, OY + 0.5D, WALL.getZ());
        tiny.setItemInHand(InteractionHand.MAIN_HAND, at(Items.PAINTING, K));
        lookDown(tiny, north.add(0.0D, 0.2D, -0.2D));
        r = ItemUse.onWorldBlock(tiny, InteractionHand.MAIN_HAND, new BlockHitResult(north, Direction.NORTH, WALL, false));
        wallPainting = one(near(world, Painting.class, north, 0.6D));
        check(r.consumesAction() && wallPainting != null && EntityItems.home(wallPainting) == K, "a 1/8 painting hangs on a normal wall (" + r + ")");
        Vec3 east = new Vec3(WALL.getX() + 1.0D, OY + 0.5D, WALL.getZ() + 0.5D);
        tiny.setItemInHand(InteractionHand.MAIN_HAND, at(Items.ITEM_FRAME, K));
        lookDown(tiny, east.add(0.2D, 0.2D, 0.0D));
        r = ItemUse.onWorldBlock(tiny, InteractionHand.MAIN_HAND, new BlockHitResult(east, Direction.EAST, WALL, false));
        wallFrame = one(near(world, ItemFrame.class, east, 0.3D));
        check(r.consumesAction() && wallFrame != null && EntityItems.home(wallFrame) == K, "a 1/8 item frame hangs on a normal wall (" + r + ")");
        stillHanging(world, "when placed");
    }

    private static <T extends Entity> T one(List<T> l) {
        return l.size() == 1 ? l.get(0) : null;
    }

    private void stillHanging(ServerLevel world, String when) {
        for (Entity e : new Entity[]{frame, painting, wallFrame, wallPainting}) {
            if (e == null) continue;
            AABB b = e.getBoundingBox();
            boolean small = Math.max(b.getXsize(), Math.max(b.getYsize(), b.getZsize())) <= 4.0D / 8.0D + 1.0E-6D;
            check(!e.isRemoved() && world.getEntity(e.getUUID()) == e && small,
                    "the 1/8 " + e.getType().toShortString() + " is still on its wall " + when + " (" + e.isRemoved() + ", box " + b + ")");
        }
    }

    // ------------------------------------------------------------------ drops (D341)

    private void broken(ServerLevel world) {
        if (waterBoat != null) {
            waterBoat.hurtServer(world, world.damageSources().generic(), 100.0F);
            List<ItemEntity> d = near(world, ItemEntity.class, POOL, 1.0D);
            check(d.size() == 1 && d.get(0).getItem().is(Items.OAK_BOAT) && d.get(0).getItem().getCount() == 1 && ItemScale.of(d.get(0).getItem()) == K,
                    "a broken 1/8 boat drops one 1/8 boat item (" + items(d) + ")");
        }
        if (cart != null) {
            Vec3 at = cart.position();
            cart.hurtServer(world, world.damageSources().generic(), 100.0F);
            List<ItemEntity> d = near(world, ItemEntity.class, at, 0.6D);
            check(d.size() == 1 && d.get(0).getItem().is(Items.MINECART) && ItemScale.of(d.get(0).getItem()) == K,
                    "a broken 1/8 minecart drops one 1/8 minecart item (" + items(d) + ")");
        }
        if (chestBoat != null) {
            Vec3 at = chestBoat.position();
            chestBoat.hurtServer(world, world.damageSources().generic(), 100.0F);
            List<ItemEntity> d = near(world, ItemEntity.class, at, 1.0D);
            boolean boat = d.stream().anyMatch(e -> e.getItem().is(Items.OAK_CHEST_BOAT) && ItemScale.of(e.getItem()) == K);
            boolean diamond = d.stream().anyMatch(e -> e.getItem().is(Items.DIAMOND) && ItemScale.of(e.getItem()) == K);
            check(d.size() == 2 && boat && diamond, "a broken 1/8 chest boat drops a 1/8 chest boat and its 1/8 diamond (" + items(d) + ")");
        }
    }

    private static String items(List<ItemEntity> l) {
        StringBuilder b = new StringBuilder();
        for (ItemEntity e : l) b.append(e.getItem()).append(" k=").append(ItemScale.of(e.getItem())).append("; ");
        return b.toString();
    }

    // ------------------------------------------------------------------ end crystal (D342)

    private void crystalPlaced(ServerLevel world) {
        tiny.setItemInHand(InteractionHand.MAIN_HAND, at(Items.END_CRYSTAL, K));
        lookDown(tiny, face(OBSIDIAN, Direction.UP).add(-0.4D, 0.3D, 0.0D)); // not in the crystal's 1x2x1 placement box
        InteractionResult r = ItemUse.useOn(tiny, InteractionHand.MAIN_HAND, hit(OBSIDIAN, Direction.UP));
        crystal = one(near(world, EndCrystal.class, face(OBSIDIAN, Direction.UP), 0.3D));
        check(r.consumesAction() && crystal != null && EntityItems.home(crystal) == K && Math.abs(crystal.getBbWidth() - 2.0D / 8.0D) < 1.0E-3D,
                "a 1/8 end crystal on 1/8 obsidian is a 1/8 crystal (" + r + ", " + (crystal == null ? null : crystal.getBbWidth()) + ")");
    }

    private void crystalPower(ServerLevel world, LatticeWorld w) {
        if (crystal == null) return;
        EntityItems.lastCrystalPower = Float.NaN;
        crystal.hurtServer(world, world.damageSources().generic(), 1.0F);
        LatticeWorld.At dirt = w.at(DIRT);
        check(Math.abs(EntityItems.lastCrystalPower - 0.75F) < 1.0E-4F, "a 1/8 end crystal explodes with power 6/8 in world units (" + EntityItems.lastCrystalPower + ")");
        check((dirt == null || !dirt.state().is(Blocks.DIRT)) && world.getBlockState(FAR_DIRT).is(Blocks.DIRT),
                "its blast takes 1/8 dirt beside it and leaves a normal dirt 2 blocks away (" + (dirt == null ? null : dirt.state()) + ")");
    }

    // ------------------------------------------------------------------ loot (D341) and maps (D344)

    private void loot(ServerLevel world) {
        LivingEntity cow = EntityTypes.COW.create(world, EntitySpawnReason.COMMAND);
        cow.snapTo(OX + 38.5D, OY, OZ + 6.5D, 0.0F, 0.0F);
        Bodies.setTestSize(cow, 0.125D);
        world.addFreshEntity(cow);
        cow.hurtServer(world, world.damageSources().generic(), 1000.0F);
        List<ItemEntity> d = near(world, ItemEntity.class, cow.position(), 1.0D);
        boolean beef = d.stream().anyMatch(e -> e.getItem().is(Items.BEEF));
        boolean allFine = !d.isEmpty() && d.stream().allMatch(e -> ItemScale.of(e.getItem()) == K);
        check(beef && allFine, "a 1/8 cow drops 1/8 beef and leather (" + items(d) + ")");
        d.forEach(Entity::discard);
        LivingEntity big = EntityTypes.COW.create(world, EntitySpawnReason.COMMAND);
        big.snapTo(OX + 38.5D, OY, OZ + 6.5D, 0.0F, 0.0F);
        world.addFreshEntity(big);
        big.hurtServer(world, world.damageSources().generic(), 1000.0F);
        d = near(world, ItemEntity.class, big.position(), 1.5D);
        check(!d.isEmpty() && d.stream().allMatch(e -> ItemScale.of(e.getItem()) == 0), "a normal cow drops normal loot (" + items(d) + ")");
        d.forEach(Entity::discard);
    }

    private void maps(ServerLevel world) {
        BlockPos cell = new BlockPos(OX + 22, OY, OZ + 2);
        BlockState marker = world.getBlockState(cell);
        check(gulliverblocks.block.LatticeMarkerBlock.is(marker) && marker.getMapColor(world, cell) == MapColor.STONE,
                "a map shows a world cell with a 1/8 stone as stone (" + marker + ", " + marker.getMapColor(world, cell) + ")");
    }

    // ------------------------------------------------------------------ after the restart

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        // starts at tick 20: forcing chunks at tick 0 disturbs P5's tick-1 export checks (SESSION_PROMPT gotchas)
        if (tick == 20) {
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 48, OZ + 10, true);
        } else if (tick == 50) {
            List<AbstractBoat> boats = near(world, AbstractBoat.class, FINE_POOL, 0.8D);
            AbstractBoat b = boats.size() == 1 ? boats.get(0) : null;
            check(b != null && EntityItems.home(b) == K && Math.abs(b.getBbWidth() - 1.375D / 8.0D) < 1.0E-3D,
                    "after the restart the 1/8 boat is still a 1/8 boat (" + boats + ")");
            hangingAfterRestart(world, ItemFrame.class, face(FRAME_WALL, Direction.NORTH), FRAME_WALL.x(), FRAME_WALL.y(), FRAME_WALL.z() - 1, "item frame");
            hangingAfterRestart(world, Painting.class, face(PAINTING_WALL, Direction.NORTH), PAINTING_WALL.x(), PAINTING_WALL.y(), PAINTING_WALL.z() - 1, "painting");
            SelfTest.forceArea(world, OX - 2, OZ - 2, OX + 48, OZ + 10, false);
        }
    }

    private static void hangingAfterRestart(ServerLevel world, Class<? extends BlockAttachedEntity> type, Vec3 at, int x, int y, int z, String what) {
        List<? extends BlockAttachedEntity> l = world.getEntitiesOfClass(type, new AABB(at, at).inflate(0.3D));
        BlockAttachedEntity e = l.size() == 1 ? l.get(0) : null;
        boolean ok = e != null && EntityItems.home(e) == K && e.getPos().equals(new BlockPos(x, y, z))
                && e.getBoundingBox().getXsize() <= 0.5D && Hanging.survives(e);
        check(ok, "after the restart the 1/8 " + what + " hangs on its 1/8 wall (" + (e == null ? l : e.getPos() + " " + e.getBoundingBox()) + ")");
    }
}
