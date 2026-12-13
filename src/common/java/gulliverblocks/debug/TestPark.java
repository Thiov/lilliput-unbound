//#if MC >= 26.3
package gulliverblocks.debug;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * A survival test park for the owner's own play-testing and filming (round 9): a dedicated server started with
 * {@code -Dlilliput_unbound.testpark=true} ({@code scripts/testpark.sh}) flattens a park at the world spawn, builds
 * one labelled station per feature, fills kit chests with items of every size, sets survival-friendly rules, saves
 * and stops. Not part of the self-test; the world is copied into a game instance afterwards.
 */
public final class TestPark {
    public static final boolean ENABLED = Boolean.getBoolean("lilliput_unbound.testpark");
    private static final int W = 60, D = 48, PLOT = 12;
    private static int start = -1;
    private static boolean done;
    private static int X0, Z0, F;
    private static final List<String> problems = new ArrayList<>();

    private TestPark() {}

    public static void onTickEnd(MinecraftServer server) {
        if (!ENABLED || done) return;
        if (start < 0) {
            if (server.getTickCount() < 40) return;
            start = server.getTickCount();
        }
        int t = server.getTickCount() - start;
        ServerLevel world = server.overworld();
        try {
            if (t == 0) prepare(server, world);
            else if (t == 2) flatten(world);
            else if (t == 4) stations(world, LatticeWorld.of(world));
            else if (t == 40) mobs(world);
            else if (t == 80) finish(server, world);
        } catch (Throwable e) {
            GulliverBlocks.LOGGER.error("test park failed", e);
            GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND TESTPARK FAIL {}", e);
            done = true;
            server.halt(false);
        }
    }

    private static void command(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    // ------------------------------------------------------------------ the ground

    private static void prepare(MinecraftServer server, ServerLevel world) {
        BlockPos s = world.getRespawnData().pos();
        X0 = s.getX() - 6;
        Z0 = s.getZ() + 3;
        SelfTest.forceArea(world, X0 - 16, Z0 - 24, X0 + W + 16, Z0 + D + 16, true);
        F = Math.max(world.getSeaLevel() + 1, world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.getX(), s.getZ()) - 1);
        // survival, with commands for /gulliver size; rules that make testing easier
        try {
            java.lang.reflect.Field f = net.minecraft.world.level.storage.PrimaryLevelData.class.getDeclaredField("settings");
            f.setAccessible(true);
            if (server.getWorldData() instanceof net.minecraft.world.level.storage.PrimaryLevelData data)
                f.set(data, ((net.minecraft.world.level.LevelSettings) f.get(data)).withAllowCommands(true));
        } catch (ReflectiveOperationException e) {
            problems.add("cheats not switched on: " + e);
        }
        for (String c : new String[]{"gamerule keepInventory true", "gamerule keep_inventory true", "gamerule doInsomnia false",
                "gamerule spawn_phantoms false", "gamerule doWeatherCycle false", "gamerule advance_weather false", "weather clear",
                "time set 1000", "difficulty normal", "defaultgamemode survival"})
            command(server, c);
        command(server, String.format(java.util.Locale.ROOT, "setworldspawn %d %d %d 0", X0 + 6, F + 1, Z0 - 3));
    }

    private static void flatten(ServerLevel world) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int x = X0 - 6; x <= X0 + W + 6; x++)
            for (int z = Z0 - 10; z <= Z0 + D + 6; z++)
                for (int y = F - 4; y <= F + 40; y++)
                    world.setBlock(m.set(x, y, z), y < F ? dirt : y == F ? grass : air, Block.UPDATE_CLIENTS);
        // light, so no monsters spawn in the park at night
        for (int x = X0 - 4; x <= X0 + W + 4; x += 6) {
            world.setBlock(m.set(x, F + 1, Z0 - 8), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(m.set(x, F + 1, Z0 + D + 4), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int z = Z0 - 8; z <= Z0 + D + 4; z += 6) {
            world.setBlock(m.set(X0 - 4, F + 1, z), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
            world.setBlock(m.set(X0 + W + 4, F + 1, z), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int px = 0; px < 5; px++)
            for (int pz = 0; pz < 4; pz++)
                world.setBlock(m.set(X0 + px * PLOT + 10, F + 1, Z0 + pz * PLOT + 10), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
    }

    // ------------------------------------------------------------------ helpers

    private static BlockPos plot(int col, int row) {
        return new BlockPos(X0 + col * PLOT, F, Z0 + row * PLOT);
    }

    private static void pad(ServerLevel world, BlockPos p) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 10; x++)
            for (int z = 0; z < 10; z++) world.setBlock(m.set(p.getX() + x, F, p.getZ() + z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void sign(ServerLevel world, BlockPos p, String... lines) {
        BlockPos at = new BlockPos(p.getX() + 4, F + 1, p.getZ() - 1);
        world.setBlockAndUpdate(at, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 8));
        if (world.getBlockEntity(at) instanceof SignBlockEntity s) {
            List<Component> l = new ArrayList<>();
            for (int i = 0; i < 4; i++) l.add(Component.literal(i < lines.length ? lines[i] : ""));
            s.setText(new SignText(l, l, DyeColor.BLACK, false), SignTextSlot.FRONT);
            s.setText(new SignText(l, l, DyeColor.BLACK, false), SignTextSlot.BACK);
        }
    }

    /** A block of lattice k in the cell (k < 0: dx, dy, dz cells into world cell wx, wy, wz; k > 0: the cell holding it). */
    private static void put(LatticeWorld w, int k, int wx, int wy, int wz, int dx, int dy, int dz, BlockState state) {
        int x, y, z;
        if (k < 0) {
            x = (wx << -k) + dx;
            y = (wy << -k) + dy;
            z = (wz << -k) + dz;
        } else {
            x = Math.floorDiv(wx, 1 << k) + dx;
            y = Math.floorDiv(wy, 1 << k) + dy;
            z = Math.floorDiv(wz, 1 << k) + dz;
        }
        String err = w.place(k, x, y, z, state, true);
        if (err != null && problems.size() < 40) problems.add(k + " " + state.getBlock() + " at " + wx + "," + wy + "," + wz + ": " + err);
    }

    private static ItemStack at(Item item, int count, int k) {
        return ItemScale.with(new ItemStack(item, count), k);
    }

    private static void chest(ServerLevel world, BlockPos pos, ItemStack... items) {
        world.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        if (!(world.getBlockEntity(pos) instanceof Container c)) {
            problems.add("no chest at " + pos);
            return;
        }
        for (int i = 0; i < items.length && i < c.getContainerSize(); i++) c.setItem(i, items[i]);
    }

    /** A y at or above {@code y} where a cell of a 2^k lattice starts (big blocks sit on whole cells). */
    private static int aligned(int y, int k) {
        int s = 1 << k;
        return Math.floorDiv(y + s - 1, s) * s;
    }

    // ------------------------------------------------------------------ the stations

    private static void stations(ServerLevel world, LatticeWorld w) {
        start(world);
        house(world, w);
        redstone(world, w);
        plates(world, w);
        storage(world, w);
        water(world, w);
        farm(world, w);
        contact(world, w);
        archery(world, w);
        big(world, w);
        press(world, w);
        sign(world, plot(0, 2), "1/8 ANIMALS", "a pen of 1/8", "cows, sheep,", "pigs, chickens");
        pad(world, plot(0, 2));
        BlockPos pen = plot(0, 2);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 10; i++) {
            world.setBlockAndUpdate(m.set(pen.getX() + i, F + 1, pen.getZ()), Blocks.OAK_FENCE.defaultBlockState());
            world.setBlockAndUpdate(m.set(pen.getX() + i, F + 1, pen.getZ() + 9), Blocks.OAK_FENCE.defaultBlockState());
            world.setBlockAndUpdate(m.set(pen.getX(), F + 1, pen.getZ() + i), Blocks.OAK_FENCE.defaultBlockState());
            world.setBlockAndUpdate(m.set(pen.getX() + 9, F + 1, pen.getZ() + i), Blocks.OAK_FENCE.defaultBlockState());
        }
        world.setBlockAndUpdate(m.set(pen.getX() + 4, F + 1, pen.getZ()), Blocks.OAK_FENCE_GATE.defaultBlockState());
    }

    private static void start(ServerLevel world) {
        BlockPos p = plot(0, 0);
        pad(world, p);
        sign(world, p, "START HERE", "kit chests:", "normal, 1/8,", "1/2 and more");
        chest(world, p.offset(1, 1, 3),
                new ItemStack(gulliverblocks.init.GBItems.LATTICE_WAND), new ItemStack(gulliverblocks.init.GBItems.PRESS, 2),
                new ItemStack(Items.DIRT, 64), new ItemStack(Items.STONE, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.GLASS, 64),
                new ItemStack(Items.REDSTONE, 64), new ItemStack(Items.REDSTONE_TORCH, 16), new ItemStack(Items.LEVER, 8),
                new ItemStack(Items.STONE_PRESSURE_PLATE, 8), new ItemStack(Items.REDSTONE_LAMP, 8), new ItemStack(Items.OAK_DOOR, 4),
                new ItemStack(Items.DYE.pick(DyeColor.CYAN), 32), new ItemStack(Items.DYE.pick(DyeColor.PURPLE), 32), new ItemStack(Items.RED_MUSHROOM, 16),
                new ItemStack(Items.BROWN_MUSHROOM, 16), new ItemStack(Items.PAPER, 16), new ItemStack(Items.BREAD, 64),
                new ItemStack(Items.COOKED_BEEF, 64), new ItemStack(Items.TORCH, 64), new ItemStack(Items.CHEST, 8),
                new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.IRON_PICKAXE),
                new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 64));
        chest(world, p.offset(4, 1, 3),
                at(Items.BOW, 1, -3), at(Items.CROSSBOW, 1, -3), at(Items.TRIDENT, 1, -3), at(Items.ARROW, 64, -3), at(Items.ARROW, 64, -2),
                at(Items.IRON_SWORD, 1, -3), at(Items.IRON_PICKAXE, 1, -3), at(Items.IRON_AXE, 1, -3), at(Items.IRON_SHOVEL, 1, -3),
                at(Items.SHIELD, 1, -3), at(Items.IRON_HELMET, 1, -3), at(Items.IRON_CHESTPLATE, 1, -3), at(Items.IRON_LEGGINGS, 1, -3),
                at(Items.IRON_BOOTS, 1, -3), at(Items.OAK_BOAT, 1, -3), at(Items.MINECART, 1, -3), at(Items.RAIL, 64, -3),
                at(Items.FISHING_ROD, 1, -3), at(Items.SNOWBALL, 16, -3), at(Items.EGG, 16, -3), at(Items.ENDER_PEARL, 16, -3),
                at(Items.FIREWORK_ROCKET, 16, -3), at(Items.BREAD, 64, -3), at(Items.APPLE, 64, -3), at(Items.CAKE, 1, -3));
        chest(world, p.offset(7, 1, 3),
                at(Items.CHEST, 8, -3), at(Items.FURNACE, 4, -3), at(Items.CRAFTING_TABLE, 4, -3), at(Items.BED.pick(DyeColor.RED), 1, -3),
                at(Items.OAK_DOOR, 4, -3), at(Items.TORCH, 64, -3), at(Items.OAK_PLANKS, 64, -3), at(Items.STONE, 64, -3),
                at(Items.DIRT, 64, -3), at(Items.GLASS, 64, -3), at(Items.REDSTONE, 64, -3), at(Items.LEVER, 8, -3),
                at(Items.STONE_PRESSURE_PLATE, 8, -3), at(Items.REDSTONE_LAMP, 8, -3), at(Items.WHEAT_SEEDS, 32, -3),
                at(Items.BONE_MEAL, 32, -3), at(Items.WATER_BUCKET, 1, -3), at(Items.LAVA_BUCKET, 1, -3), at(Items.COW_SPAWN_EGG, 4, -3),
                at(Items.PIG_SPAWN_EGG, 4, -3), at(Items.ZOMBIE_SPAWN_EGG, 4, -3), at(Items.SKELETON_SPAWN_EGG, 4, -3),
                at(Items.VILLAGER_SPAWN_EGG, 2, -3), at(Items.OAK_PLANKS, 64, -1), at(Items.STONE, 64, 1), at(Items.OAK_BOAT, 1, -1));
    }

    private static void house(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(1, 0);
        pad(world, p);
        sign(world, p, "1/8 HOUSE", "shrink with", "cyan dye or", "/gulliver size");
        int wx = p.getX() + 2, wy = F + 1, wz = p.getZ() + 2;
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState(), glass = Blocks.GLASS.defaultBlockState();
        for (int x = 0; x < 24; x++)
            for (int z = 0; z < 24; z++)
                for (int y = 0; y < 7; y++) {
                    boolean edge = x == 0 || x == 23 || z == 0 || z == 23;
                    boolean doorway = z == 0 && (x == 11 || x == 12) && y < 3;
                    if (y == 6) put(w, -3, wx, wy, wz, x, y, z, planks);
                    else if (edge && !doorway) put(w, -3, wx, wy, wz, x, y, z, y == 3 && x % 4 == 2 ? glass : planks);
                }
        put(w, -3, wx, wy, wz, 3, 0, 20, Blocks.CRAFTING_TABLE.defaultBlockState());
        put(w, -3, wx, wy, wz, 5, 0, 20, Blocks.FURNACE.defaultBlockState());
        put(w, -3, wx, wy, wz, 7, 0, 20, Blocks.CHEST.defaultBlockState());
        put(w, -3, wx, wy, wz, 18, 0, 20, Blocks.TORCH.defaultBlockState());
        put(w, -3, wx, wy, wz, 4, 0, 4, Blocks.TORCH.defaultBlockState());
        put(w, -3, wx, wy, wz, 19, 0, 4, Blocks.TORCH.defaultBlockState());
    }

    private static void redstone(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(2, 0);
        pad(world, p);
        sign(world, p, "REDSTONE", "1/8 lever by the", "door opens it;", "the far one can't");
        BlockPos stone = p.offset(3, 1, 3), door = p.offset(4, 1, 3);
        world.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        world.setBlock(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER).setValue(DoorBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        world.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER).setValue(DoorBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        // a source's reach counts in its own scale (D427): the 1/8 lever on the stone's edge by the door opens it, the one on
        // the far side powers only its own 1/8 block of the stone, seven 1/8 blocks from the door
        put(w, -3, stone.getX(), stone.getY() + 1, stone.getZ(), 7, 0, 3,
                Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
        put(w, -3, stone.getX(), stone.getY() + 1, stone.getZ(), 0, 0, 3,
                Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
        // a 1/8 lever, eight cells of 1/8 dust and a 1/8 lamp on the normal floor
        int wx = p.getX() + 2, wy = F + 1, wz = p.getZ() + 7;
        put(w, -3, wx, wy, wz, 0, 0, 3, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.EAST));
        for (int i = 1; i <= 8; i++) put(w, -3, wx, wy, wz, i, 0, 3, Blocks.REDSTONE_WIRE.defaultBlockState());
        put(w, -3, wx, wy, wz, 9, 0, 3, Blocks.REDSTONE_LAMP.defaultBlockState());
        // normal dust that climbs onto 1/8 dust (D381)
        world.setBlockAndUpdate(p.offset(6, 1, 7), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        world.setBlockAndUpdate(p.offset(7, 1, 7), Blocks.REDSTONE_WIRE.defaultBlockState());
        world.setBlockAndUpdate(p.offset(8, 1, 7), Blocks.REDSTONE_LAMP.defaultBlockState());
    }

    private static void plates(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(3, 0);
        pad(world, p);
        sign(world, p, "PLATES", "step on the 1/8", "and the 2x one;", "lamps show it");
        int wx = p.getX() + 2, wy = F + 1, wz = p.getZ() + 3;
        for (int x = 2; x <= 5; x++) for (int z = 2; z <= 5; z++) put(w, -3, wx, wy, wz, x, 0, z, Blocks.SMOOTH_STONE.defaultBlockState());
        put(w, -3, wx, wy, wz, 3, 1, 3, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
        put(w, -3, wx, wy, wz, 4, 1, 3, Blocks.REDSTONE_LAMP.defaultBlockState());
        int y2 = aligned(F + 1, 1), x2 = p.getX() + 5 + Math.floorMod(-(p.getX() + 5), 2), z2 = p.getZ() + 4 + Math.floorMod(-(p.getZ() + 4), 2);
        for (int y = F + 1; y < y2; y++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) world.setBlockAndUpdate(new BlockPos(x2 + x, y, z2 + z), Blocks.STONE.defaultBlockState());
        put(w, 1, x2, y2, z2, 0, 0, 0, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
        world.setBlockAndUpdate(new BlockPos(x2 + 2, y2, z2), Blocks.REDSTONE_LAMP.defaultBlockState());
    }

    private static void storage(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(4, 0);
        pad(world, p);
        sign(world, p, "STORAGE", "chests hold their", "size or smaller;", "machines exact");
        chest(world, p.offset(2, 1, 3), at(Items.DIAMOND, 16, -3), at(Items.IRON_INGOT, 32, -3), at(Items.OAK_LOG, 16, -1), new ItemStack(Items.DIAMOND, 4));
        put(w, -1, p.getX() + 5, F + 1, p.getZ() + 3, 0, 0, 0, Blocks.CHEST.defaultBlockState());
        put(w, -1, p.getX() + 6, F + 1, p.getZ() + 3, 0, 0, 0, Blocks.FURNACE.defaultBlockState());
        put(w, -1, p.getX() + 7, F + 1, p.getZ() + 3, 0, 0, 0, Blocks.BARREL.defaultBlockState());
        int y2 = aligned(F + 1, 1), x2 = p.getX() + 3 + Math.floorMod(-(p.getX() + 3), 2), z2 = p.getZ() + 6 + Math.floorMod(-(p.getZ() + 6), 2);
        for (int y = F + 1; y < y2; y++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) world.setBlockAndUpdate(new BlockPos(x2 + x, y, z2 + z), Blocks.STONE.defaultBlockState());
        put(w, 1, x2, y2, z2, 0, 0, 0, Blocks.CHEST.defaultBlockState());
    }

    private static void water(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(0, 1);
        pad(world, p);
        sign(world, p, "WATER & BOATS", "1/8 pond (left),", "normal pond;", "1/8 boats here");
        int wx = p.getX() + 1, wy = F + 1, wz = p.getZ() + 1;
        for (int x = 0; x < 32; x++)
            for (int z = 0; z < 24; z++) {
                boolean rim = x == 0 || x == 31 || z == 0 || z == 23;
                put(w, -3, wx, wy, wz, x, 0, z, rim ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
                if (rim) put(w, -3, wx, wy, wz, x, 1, z, Blocks.STONE.defaultBlockState());
            }
        for (int x = 5; x <= 8; x++) for (int z = 2; z <= 7; z++) world.setBlockAndUpdate(new BlockPos(p.getX() + x, F, p.getZ() + z), Blocks.WATER.defaultBlockState());
        for (int i = 0; i < 2; i++) {
            Entity boat = EntityTypes.OAK_BOAT.create(world, EntitySpawnReason.COMMAND);
            if (boat == null) continue;
            boat.snapTo(p.getX() + (i == 0 ? 2.5D : 6.5D), i == 0 ? F + 1.125D : F + 1.0D, p.getZ() + 2.5D, 0.0F, 0.0F);
            boat.addTag(gulliverblocks.matter.Exporter.HOME + -3);
            world.addFreshEntity(boat);
        }
    }

    private static void farm(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(1, 1);
        pad(world, p);
        sign(world, p, "FARM", "1/8 wheat on 1/8", "and on normal", "farmland");
        int wx = p.getX() + 1, wy = F + 1, wz = p.getZ() + 2;
        for (int x = 0; x < 24; x++)
            for (int z = 0; z < 16; z++) {
                boolean channel = z == 8;
                put(w, -3, wx, wy, wz, x, 0, z, channel ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7));
                if (!channel) put(w, -3, wx, wy, wz, x, 1, z, Blocks.WHEAT.defaultBlockState());
            }
        for (int x = 5; x <= 8; x++) {
            world.setBlockAndUpdate(new BlockPos(p.getX() + x, F, p.getZ() + 6), Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7));
            world.setBlockAndUpdate(new BlockPos(p.getX() + x, F, p.getZ() + 7), Blocks.WATER.defaultBlockState());
            for (int c = 0; c < 8; c += 2) put(w, -3, p.getX() + x, F + 1, p.getZ() + 6, c, 0, 3, Blocks.WHEAT.defaultBlockState());
        }
    }

    private static void contact(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(2, 1);
        pad(world, p);
        sign(world, p, "CONTACT", "1/8 cactus, magma,", "cobweb, slime,", "honey: walk on them");
        int wy = F + 1;
        int[][] spots = {{1, 2}, {4, 2}, {7, 2}, {1, 6}, {4, 6}};
        BlockState[] what = {Blocks.CACTUS.defaultBlockState(), Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.COBWEB.defaultBlockState(),
                Blocks.SLIME_BLOCK.defaultBlockState(), Blocks.HONEY_BLOCK.defaultBlockState()};
        for (int i = 0; i < spots.length; i++) {
            int wx = p.getX() + spots[i][0], wz = p.getZ() + spots[i][1];
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) {
                    if (i == 0) {
                        put(w, -3, wx, wy, wz, x, 0, z, Blocks.SAND.defaultBlockState());
                        if (x % 4 == 1 && z % 4 == 1) put(w, -3, wx, wy, wz, x, 1, z, what[i]);
                    } else if (i == 2) {
                        if ((x + z) % 3 == 0) put(w, -3, wx, wy, wz, x, 0, z, what[i]);
                    } else {
                        put(w, -3, wx, wy, wz, x, 0, z, what[i]);
                    }
                }
        }
    }

    private static void archery(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(3, 1);
        pad(world, p);
        sign(world, p, "ARCHERY", "shoot normal and", "1/8 targets with", "bows of each size");
        for (int x = 2; x <= 7; x++) for (int y = 1; y <= 3; y++) world.setBlockAndUpdate(new BlockPos(p.getX() + x, F + y, p.getZ() + 9), Blocks.HAY_BLOCK.defaultBlockState());
        world.setBlockAndUpdate(new BlockPos(p.getX() + 3, F + 2, p.getZ() + 8), Blocks.TARGET.defaultBlockState());
        for (int x = 0; x < 8; x++) for (int y = 0; y < 8; y++) if ((x + y) % 2 == 0) put(w, -3, p.getX() + 6, F + 2, p.getZ() + 8, x, y, 7, Blocks.TARGET.defaultBlockState());
    }

    private static void big(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(4, 1);
        pad(world, p);
        sign(world, p, "BIG BLOCKS", "2x steps and a", "4x block; climb", "as a giant");
        int x2 = p.getX() + 1 + Math.floorMod(-(p.getX() + 1), 2), z2 = p.getZ() + 1 + Math.floorMod(-(p.getZ() + 1), 2), y2 = aligned(F + 1, 1);
        for (int y = F + 1; y < y2; y++) for (int x = 0; x < 6; x++) for (int z = 0; z < 2; z++) world.setBlockAndUpdate(new BlockPos(x2 + x, y, z2 + z), Blocks.STONE.defaultBlockState());
        for (int s = 0; s < 3; s++) for (int h = 0; h <= s; h++) put(w, 1, x2 + 2 * s, y2 + 2 * h, z2, 0, 0, 0, Blocks.STONE_BRICKS.defaultBlockState());
        int x4 = p.getX() + 4 + Math.floorMod(-(p.getX() + 4), 4), z4 = p.getZ() + 5 + Math.floorMod(-(p.getZ() + 5), 4), y4 = aligned(F + 1, 2);
        for (int y = F + 1; y < y4; y++) for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) world.setBlockAndUpdate(new BlockPos(x4 + x, y, z4 + z), Blocks.STONE.defaultBlockState());
        put(w, 2, x4, y4, z4, 0, 0, 0, Blocks.OAK_LOG.defaultBlockState());
    }

    private static void press(ServerLevel world, LatticeWorld w) {
        BlockPos p = plot(1, 2);
        pad(world, p);
        sign(world, p, "PRESS & WAND", "Press: 1 item <-> 8", "of the next size;", "wand: load, place");
        world.setBlockAndUpdate(p.offset(3, 1, 3), gulliverblocks.init.GBBlocks.PRESS.defaultBlockState());
        world.setBlockAndUpdate(p.offset(4, 1, 3), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        chest(world, p.offset(6, 1, 3), new ItemStack(Items.DIAMOND, 8), new ItemStack(Items.IRON_SWORD), at(Items.DIAMOND, 64, -1),
                new ItemStack(Items.DIRT, 64), new ItemStack(Items.STONE, 64), new ItemStack(gulliverblocks.init.GBItems.LATTICE_WAND));
    }

    // ------------------------------------------------------------------ animals and the end

    private static void mobs(ServerLevel world) {
        BlockPos pen = plot(0, 2);
        EntityType<?>[] kinds = {EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.PIG, EntityTypes.CHICKEN};
        int i = 0;
        for (EntityType<?> kind : kinds) {
            for (int n = 0; n < 2; n++) {
                Entity e = kind.create(world, EntitySpawnReason.COMMAND);
                if (!(e instanceof Mob mob)) continue;
                mob.snapTo(pen.getX() + 2.5D + (i % 3) * 2, F + 1.0D, pen.getZ() + 2.5D + (i / 3) * 2, 0.0F, 0.0F);
                mob.setPersistenceRequired();
                world.addFreshEntity(mob);
                gulliverblocks.matter.Exporter.bodyOfLattice((LivingEntity) mob, -3);
                i++;
            }
        }
        Entity cow = EntityTypes.COW.create(world, EntitySpawnReason.COMMAND);
        if (cow instanceof Mob m) {
            m.snapTo(pen.getX() + 7.5D, F + 1.0D, pen.getZ() + 7.5D, 0.0F, 0.0F);
            m.setPersistenceRequired();
            world.addFreshEntity(m);
        }
    }

    private static void finish(MinecraftServer server, ServerLevel world) {
        LatticeWorld w = LatticeWorld.of(world);
        SelfTest.settle(w);
        SelfTest.forceArea(world, X0 - 16, Z0 - 24, X0 + W + 16, Z0 + D + 16, false);
        GulliverBlocks.LOGGER.info("test park at x {}..{}, z {}..{}, floor y {}; spawn {} {} {}", X0, X0 + W, Z0, Z0 + D, F, X0 + 6, F + 1, Z0 - 3);
        for (String p : problems) GulliverBlocks.LOGGER.info("test park problem: {}", p);
        GulliverBlocks.LOGGER.info("LILLIPUT UNBOUND TESTPARK DONE ({} problems)", problems.size());
        done = true;
        server.halt(false);
    }
}
//#endif
