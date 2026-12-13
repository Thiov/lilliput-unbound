package gulliverblocks.debug;

import com.mojang.authlib.GameProfile;
import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.family.Sight;
import gulliverblocks.family.Watchers;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.matter.Exporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
//#if MC >= 1.20.5
import net.minecraft.util.ProblemReporter;
//#endif
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * Round 6, block families across scales (docs/status/R6-blocks.md, D350–D353; part index 23). Soil of another scale:
 * a 1/8 wheat planted by a player on a normal farmland's top slice grows by random ticks and survives the restart; dry
 * normal farmland under a 1/8 crop stays farmland; the 1/8 wheat pops when the normal farmland under it becomes dirt;
 * a 1/8 sapling planted on normal grass, 1/8 sugar cane on normal sand at the edge by normal water (not in the middle),
 * 1/8 nether wart on normal soul sand. A 1/8 spawner on normal grass wakes for a normal player one block away (not
 * four) and spawns 1/8 pigs into the world. A 1/8 beacon gives speed to a normal player 1.5 blocks away, not 6 blocks
 * away. A 1/8 hopper sucks in a 1/8 item entity of the world, not a normal one.
 */
public final class SelfTestR6Blocks implements SelfTestPart {
    private static final int K = -3;
    private static final int OX = SelfTestPart.origin(23), OY = 104, OZ = SelfTestPart.origin(23);
    private static final Box AREA = new Box(OX - 2, OY - 1, OZ - 2, OX + 24, OY + 4, OZ + 20);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();

    // soil: F wet farmland (water two blocks east, roofed basin), G dry farmland, H farmland that becomes dirt
    private static final BlockPos F = new BlockPos(OX + 2, OY, OZ + 2), WATER = new BlockPos(OX + 4, OY, OZ + 2);
    private static final BlockPos G = new BlockPos(OX + 12, OY, OZ + 2), H = new BlockPos(OX + 16, OY, OZ + 2);
    private static final BlockPos GRASS = new BlockPos(OX + 2, OY, OZ + 6), SAND = new BlockPos(OX + 6, OY, OZ + 6),
            SAND_WATER = new BlockPos(OX + 7, OY, OZ + 6), SOUL = new BlockPos(OX + 10, OY, OZ + 6);
    // spawner on normal grass, beacon on a 1/8 iron base, hopper on normal stone
    private static final BlockPos SPAWN = new BlockPos(OX + 3, OY, OZ + 10), BEACON = new BlockPos(OX + 2, OY, OZ + 14),
            HOPPER = new BlockPos(OX + 8, OY, OZ + 14);

    private static final int BUILD = 2, FINE = 3, GROW = 4, LOOK = 6, HOPPED = 26, CHECK = 200, END = 210;

    private ServerPlayer actor, watcher, near, far;
    private ItemEntity smallItem, normalItem;

    @Override
    public String name() {
        return "R6 blocks";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "R6 blocks: " + what);
    }

    /** The 1/8 cell (dx, dy, dz) of a world cell. */
    private static Cell fine(BlockPos world, int dx, int dy, int dz) {
        return new Cell(K, (world.getX() << 3) + dx, (world.getY() << 3) + dy, (world.getZ() << 3) + dz);
    }

    /** The 1/8 cell in the middle of the bottom layer of the world cell above {@code ground}. */
    private static Cell onTop(BlockPos ground) {
        return fine(ground.above(), 4, 0, 4);
    }

    private static boolean put(LatticeWorld w, Cell c, BlockState state) {
        return w.place(c.k(), c.x(), c.y(), c.z(), state, true) == null;
    }

    private static BlockState state(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a == null ? Blocks.VOID_AIR.defaultBlockState() : a.level().getBlockState(a.pos());
    }

    private static boolean survives(LatticeWorld w, Cell c) {
        LatticeWorld.At a = w.at(c);
        return a != null && a.level().getBlockState(a.pos()).canSurvive(a.level(), a.pos());
    }

    private static Vec3 center(Cell c) {
        double s = Math.scalb(1.0D, c.k());
        return new Vec3((c.x() + 0.5D) * s, (c.y() + 0.5D) * s, (c.z() + 0.5D) * s);
    }

    /** A player with a listener but no channel, outside the world's entity sections (as SelfTestP3Gaps). */
    private static ServerPlayer player(MinecraftServer server, ServerLevel world, String name, Vec3 at) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("gulliver_blocks_r6b_" + name).getBytes()), "gb_r6b_" + name);
        ServerPlayer p = new ServerPlayer(server, world, profile, ClientInformation.createDefault());
        p.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        listener.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return p;
    }

    /** A right click with a 1/8 item on the top face of a world block (the player's hands, D350's planting). */
    private boolean plant(ServerLevel world, BlockPos ground, net.minecraft.world.item.Item item) {
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemScale.with(new ItemStack(item, 4), K));
        Vec3 top = new Vec3(ground.getX() + 0.5D, ground.getY() + world.getBlockState(ground).getShape(world, ground).max(Direction.Axis.Y),
                ground.getZ() + 0.5D);
        Hands.use(actor, InteractionHand.MAIN_HAND, new LatticeBlockHitResult(top, Direction.UP, new Cell(0, ground.getX(), ground.getY(), ground.getZ()), false));
        return true;
    }

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 1) {
            SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        } else if (tick == BUILD) {
            build(world);
        } else if (tick == FINE) {
            fineContent(server, world, w);
        } else if (tick == GROW) {
            grow(world, w);
        } else if (tick == LOOK) {
            look(server, world, w);
        } else if (tick == HOPPED) {
            hopped(w);
        } else if (tick == CHECK) {
            checks(world, w);
        } else if (tick == END) {
            Sight.testBodies.clear();
            Watchers.testPlayers.clear();
            AABB box = new AABB(AREA.minX() - 4, AREA.minY() - 4, AREA.minZ() - 4, AREA.maxX() + 4, AREA.maxY() + 8, AREA.maxZ() + 4);
            for (Entity e : world.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            SelfTest.noViolations(w, AREA, "the R6 blocks area is a valid tree");
        }
    }

    private void build(ServerLevel world) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = AREA.minX(); x < AREA.maxX(); x++)
            for (int z = AREA.minZ(); z < AREA.maxZ(); z++)
                for (int y = AREA.minY(); y < AREA.maxY(); y++) world.setBlock(m.set(x, y, z), y == OY - 1 ? STONE : AIR, Block.UPDATE_CLIENTS);
        BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
        world.setBlock(F, wet, Block.UPDATE_ALL);
        world.setBlock(F.east(), wet, Block.UPDATE_ALL);
        basin(world, WATER);
        world.setBlock(G, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(H, wet, Block.UPDATE_ALL);
        world.setBlock(GRASS, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(SAND, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
        basin(world, SAND_WATER);
        world.setBlock(SOUL, Blocks.SOUL_SAND.defaultBlockState(), Block.UPDATE_ALL);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) world.setBlock(SPAWN.offset(dx, 0, dz), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(BEACON, STONE, Block.UPDATE_ALL);
        world.setBlock(HOPPER, STONE, Block.UPDATE_ALL);
    }

    /** A water source at {@code at}, walled on its open sides and roofed (it can't flow or freeze open). */
    private static void basin(ServerLevel world, BlockPos at) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (world.getBlockState(at.relative(d)).isAir()) world.setBlock(at.relative(d), STONE, Block.UPDATE_ALL);
        world.setBlock(at.above(), STONE, Block.UPDATE_ALL);
        world.setBlock(at, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
    }

    private void fineContent(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        actor = player(server, world, "actor", new Vec3(OX + 2.5D, OY + 1.0D, OZ + 4.5D));
        // 1. Soil: a player plants 1/8 wheat on the normal wet farmland and a 1/8 sapling on normal grass
        boolean vanilla = !Blocks.WHEAT.defaultBlockState().canSurvive(world, F) && Blocks.WHEAT.defaultBlockState().canSurvive(world, F.above());
        plant(world, F, Items.WHEAT_SEEDS);
        check(vanilla && state(w, onTop(F)).is(Blocks.WHEAT), "a player plants 1/8 wheat seeds on a normal farmland (" + state(w, onTop(F)) + ")");
        plant(world, GRASS, Items.OAK_SAPLING);
        check(state(w, onTop(GRASS)).is(Blocks.OAK_SAPLING) && survives(w, onTop(GRASS)),
                "a player plants a 1/8 oak sapling on normal grass (" + state(w, onTop(GRASS)) + ")");
        boolean ok = put(w, onTop(G), Blocks.WHEAT.defaultBlockState());
        ok &= put(w, onTop(H), Blocks.WHEAT.defaultBlockState());
        Cell caneEdge = fine(SAND.above(), 7, 0, 3), caneMiddle = fine(SAND.above(), 1, 0, 3);
        ok &= put(w, caneEdge, Blocks.SUGAR_CANE.defaultBlockState());
        ok &= put(w, caneMiddle, Blocks.SUGAR_CANE.defaultBlockState());
        ok &= put(w, onTop(SOUL), Blocks.NETHER_WART.defaultBlockState());
        // 2. a 1/8 spawner of pigs on normal grass
        Cell spawner = onTop(SPAWN);
        ok &= put(w, spawner, Blocks.SPAWNER.defaultBlockState());
        LatticeWorld.At sp = w.at(spawner);
        if (sp != null && sp.level().getBlockEntity(sp.pos()) instanceof SpawnerBlockEntity be) {
            be.getSpawner().setEntityId(EntityTypes.PIG, sp.level(), sp.level().getRandom(), sp.pos());
        } else {
            ok = false;
        }
        // 3. a 1/8 beacon on a 3x3 1/8 iron base; a 1/8 hopper on normal stone
        for (int dx = 2; dx <= 4; dx++) for (int dz = 2; dz <= 4; dz++) ok &= put(w, fine(BEACON.above(), dx, 0, dz), Blocks.IRON_BLOCK.defaultBlockState());
        Cell beacon = fine(BEACON.above(), 3, 1, 3);
        ok &= put(w, beacon, Blocks.BEACON.defaultBlockState());
        LatticeWorld.At bc = w.at(beacon);
        if (bc != null && bc.level().getBlockEntity(bc.pos()) instanceof BeaconBlockEntity be) {
            CompoundTag tag = new CompoundTag();
            tag.putString("primary_effect", "minecraft:speed");
            be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, world.registryAccess(), tag));
        } else {
            ok = false;
        }
        ok &= put(w, onTop(HOPPER), Blocks.HOPPER.defaultBlockState());
        check(ok, "place the 1/8 wheat, sugar cane, nether wart, spawner, beacon base, beacon and hopper");
        check(survives(w, caneEdge) && !survives(w, caneMiddle),
                "1/8 sugar cane survives on normal sand at the edge by normal water, not in the middle of the sand (no water beside it at 1/8)");
        check(survives(w, onTop(SOUL)), "1/8 nether wart survives on normal soul sand");
        Vec3 sc = center(spawner);
        watcher = player(server, world, "watcher", new Vec3(sc.x + 1.0D, OY + 1.0D, sc.z));
        Watchers.testPlayers.add(watcher);
    }

    private void grow(ServerLevel world, LatticeWorld w) {
        LatticeWorld.At a = w.at(onTop(F));
        int age = -1;
        if (a != null && a.state().is(Blocks.WHEAT)) {
            for (int i = 0; i < 60; i++) {
                BlockState s = a.level().getBlockState(a.pos());
                if (!(s.getBlock() instanceof CropBlock crop) || crop.isMaxAge(s)) break;
                s.randomTick(a.level(), a.pos(), a.level().getRandom());
            }
            BlockState s = a.level().getBlockState(a.pos());
            age = s.getBlock() instanceof CropBlock crop ? crop.getAge(s) : -2;
        }
        check(age == 7, "the 1/8 wheat on the wet normal farmland grows to age 7 in 60 random ticks (age " + age + ")");
        // the reverse: dry normal farmland under a 1/8 crop stays farmland
        world.getBlockState(G).randomTick(world, G, world.getRandom());
        check(world.getBlockState(G).is(Blocks.FARMLAND) && state(w, onTop(G)).is(Blocks.WHEAT),
                "dry normal farmland under a 1/8 wheat stays farmland on its random tick (" + world.getBlockState(G) + ")");
        // the shape port: the normal farmland under a 1/8 wheat becomes dirt, the wheat pops at once
        boolean before = state(w, onTop(H)).is(Blocks.WHEAT);
        world.setBlock(H, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        check(before && !state(w, onTop(H)).is(Blocks.WHEAT), "the 1/8 wheat pops at once when the normal farmland under it becomes dirt ("
                + state(w, onTop(H)) + ")");
    }

    private void look(MinecraftServer server, ServerLevel world, LatticeWorld w) {
        Cell spawner = onTop(SPAWN);
        LatticeWorld.At sp = w.at(spawner);
        if (sp != null && sp.level() instanceof LatticeLevel l) {
            Vec3 c = Vec3.atCenterOf(sp.pos());
            boolean in = l.hasNearbyAlivePlayer(c.x, c.y, c.z, 16.0D);
            boolean out = l.hasNearbyAlivePlayer(c.x + 32.0D, c.y, c.z, 16.0D);
            check(in && !out, "a 1/8 spawner sees a normal player one world block away (16 1/8-blocks range), not four (" + in + ", " + out + ")");
        } else {
            check(false, "the 1/8 spawner's level");
        }
        Vec3 bc = center(fine(BEACON.above(), 3, 1, 3));
        near = player(server, world, "near", new Vec3(bc.x + 1.5D, OY + 1.0D, bc.z));
        far = player(server, world, "far", new Vec3(bc.x + 6.0D, OY + 1.0D, bc.z));
        Sight.testBodies.add(near);
        Sight.testBodies.add(far);
        // the hopper's items: a 1/8 cobblestone and a normal dirt just above the 1/8 hopper, held in place
        Vec3 hc = center(onTop(HOPPER));
        smallItem = new ItemEntity(world, hc.x, hc.y + 0.15D, hc.z, ItemScale.with(new ItemStack(Items.COBBLESTONE), K));
        normalItem = new ItemEntity(world, hc.x, hc.y + 0.15D, hc.z, new ItemStack(Items.DIRT));
        for (ItemEntity e : new ItemEntity[]{smallItem, normalItem}) {
            e.setNoGravity(true);
            e.setDeltaMovement(Vec3.ZERO);
            e.setPickUpDelay(400);
            world.addFreshEntity(e);
        }
    }

    private void hopped(LatticeWorld w) {
        LatticeWorld.At h = w.at(onTop(HOPPER));
        int cobble = 0, other = 0;
        if (h != null && h.level().getBlockEntity(h.pos()) instanceof Container box) {
            for (int i = 0; i < box.getContainerSize(); i++) {
                ItemStack s = box.getItem(i);
                if (s.is(Items.COBBLESTONE)) cobble += s.getCount();
                else if (!s.isEmpty()) other += s.getCount();
            }
        }
        check(cobble == 1 && other == 0 && smallItem.isRemoved() && !normalItem.isRemoved(),
                "a 1/8 hopper sucks in the world's 1/8 item above it, not the normal one (" + cobble + " cobblestone, " + other + " other, 1/8 item gone "
                        + smallItem.isRemoved() + ", normal item kept " + !normalItem.isRemoved() + ")");
    }

    private void checks(ServerLevel world, LatticeWorld w) {
        check(near.hasEffect(MobEffects.SPEED) && !far.hasEffect(MobEffects.SPEED),
                "a 1/8 beacon gives speed to a normal player 1.5 blocks away (12 1/8-blocks), not 6 blocks away (" + near.hasEffect(MobEffects.SPEED)
                        + ", " + far.hasEffect(MobEffects.SPEED) + ")");
        Vec3 sc = center(onTop(SPAWN));
        List<Pig> pigs = world.getEntitiesOfClass(Pig.class, new AABB(sc, sc).inflate(4.0D), p -> Exporter.home(p) == K);
        boolean small = !pigs.isEmpty() && pigs.stream().allMatch(p -> Math.abs(Bodies.size(p) - 0.125D) < 1e-6);
        check(small, "a 1/8 spawner on normal grass spawned 1/8 pigs into the world with a normal player near (" + pigs.size() + " pigs"
                + (pigs.isEmpty() ? "" : ", size " + Bodies.size(pigs.getFirst())) + ")");
    }

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, true);
        if (tick != 20) return;
        BlockState wheat = state(w, onTop(F));
        check(wheat.is(Blocks.WHEAT) && ((CropBlock) Blocks.WHEAT).getAge(wheat) == 7 && survives(w, onTop(F)) && world.getBlockState(F).is(Blocks.FARMLAND),
                "after the restart the ripe 1/8 wheat still stands on the normal farmland (" + wheat + ")");
        // random ticks may have grown it into a 1/8 oak by now: either stands on the normal grass
        BlockState sapling = state(w, onTop(GRASS));
        check((sapling.is(Blocks.OAK_SAPLING) && survives(w, onTop(GRASS))) || sapling.is(Blocks.OAK_LOG),
                "after the restart the 1/8 sapling (or the oak it grew into) still stands on normal grass (" + sapling + ")");
        SelfTest.forceArea(world, AREA.minX() - 16, AREA.minZ() - 16, AREA.maxX() + 16, AREA.maxZ() + 16, false);
    }
}
