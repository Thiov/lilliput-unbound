package gulliverblocks.debug;

import gulliverblocks.GBConfig;
import gulliverblocks.api.ItemScale;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.init.GBItems;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.CellStore.Box;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.migrate.Legacy;
import gulliverblocks.migrate.LegacyLayout;
import gulliverblocks.migrate.Migration;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * P8 Ship self-test (area index 8): the 1.x migration (DESIGN.md 18) and the
 * config.
 *
 * Phase "place": 1.x block entities in 1.x's save format (a micro host with
 * entries of all three sizes, a guest chest, an entry off the grid and
 * fluid units; big block masters on and off the grid, one with a guest, one
 * with no room; a filler) are converted directly and checked; 1.x item
 * stacks are decoded; then 1.x block entities are left in a world chunk as
 * saved data and 1.x stacks in a chest, for the restart.
 * Phase "verify": the chunk read from disk converted them on load, the
 * chest's stacks decoded as today's items, and what phase 1 converted is
 * still there.
 */
public final class SelfTestP8Ship implements SelfTestPart {
    private static final int OX = SelfTestPart.origin(8) + 8, OY = 200, OZ = SelfTestPart.origin(8) + 8;
    /** Micro host converted directly. */
    private static final BlockPos HOST = new BlockPos(OX, OY, OZ);
    /** Big blocks converted directly: 4x on the grid, 2x with a guest on the grid, 2x off the grid, 2x with no room. */
    private static final BlockPos BIG4 = new BlockPos(OX + 8, OY, OZ), BIG2 = new BlockPos(OX + 16, OY, OZ),
            BIG_OFF = new BlockPos(OX + 21, OY + 1, OZ + 1), BIG_BLOCKED = new BlockPos(OX + 29, OY + 1, OZ + 1);
    /** Left in the chunk as 1.x saved data for the restart: a micro host, a big block with a filler, a chest of 1.x stacks. */
    private static final BlockPos DISK_HOST = new BlockPos(OX, OY, OZ + 16), DISK_BIG = new BlockPos(OX + 8, OY, OZ + 16),
            DISK_CHEST = new BlockPos(OX + 16, OY, OZ + 16);

    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), TORCH = Blocks.TORCH.defaultBlockState(),
            PLANKS = Blocks.OAK_PLANKS.defaultBlockState(), GLASS = Blocks.GLASS.defaultBlockState(),
            CHEST = Blocks.CHEST.defaultBlockState(), COBBLE = Blocks.COBBLESTONE.defaultBlockState(),
            GOLD = Blocks.GOLD_BLOCK.defaultBlockState(), BARREL = Blocks.BARREL.defaultBlockState(),
            IRON = Blocks.IRON_BLOCK.defaultBlockState(), EMERALD = Blocks.EMERALD_BLOCK.defaultBlockState();

    @Override
    public String name() {
        return "P8 ship";
    }

    private static void check(boolean ok, String what) {
        SelfTest.check(ok, "P8 ship: " + what);
    }

    private static void force(ServerLevel world, boolean on) {
        SelfTest.forceArea(world, OX - 16, OZ - 16, OX + 48, OZ + 32, on);
    }

    // ------------------------------------------------------------------ 1.x save format

    /** A block state as today's codec writes it. */
    private static Tag stateTag(BlockState state) {
        return BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
    }

    /** A block state as the codec of 1.x's Minecraft (26.1, 26.2) wrote it: {Name, Properties}. */
    private static CompoundTag oldStateTag(BlockState state) {
        CompoundTag t = new CompoundTag();
        t.putString("Name", net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        CompoundTag props = new CompoundTag();
        for (var p : state.getProperties()) props.putString(p.getName(), name(state, p));
        if (!props.isEmpty()) t.put("Properties", props);
        return t;
    }

    private static <T extends Comparable<T>> String name(BlockState state, net.minecraft.world.level.block.state.properties.Property<T> p) {
        return p.getName(state.getValue(p));
    }

    /** MicroEntry.save of 1.x. */
    private static CompoundTag entry(int x, int y, int z, int size, BlockState state, CompoundTag guest) {
        CompoundTag e = new CompoundTag();
        e.putByte("x", (byte) x);
        e.putByte("y", (byte) y);
        e.putByte("z", (byte) z);
        e.putByte("s", (byte) size);
        e.put("state", (x + y + z) % 2 == 0 ? oldStateTag(state) : stateTag(state));
        if (guest != null) e.put("guest", guest);
        return e;
    }

    private static CompoundTag blockEntity(String id, BlockPos pos) {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        t.putInt("x", pos.getX());
        t.putInt("y", pos.getY());
        t.putInt("z", pos.getZ());
        return t;
    }

    /** MicroHostBlockEntity.saveAdditional of 1.x. */
    private static CompoundTag microHost(BlockPos pos, List<CompoundTag> entries, byte[] water) {
        CompoundTag t = blockEntity(Legacy.MICRO_HOST, pos);
        ListTag list = new ListTag();
        for (Tag e : entries) list.add(list.size(), e);
        t.put("entries", list);
        t.putIntArray("water", LegacyLayout.packFluid(water));
        t.putIntArray("lava", LegacyLayout.packFluid(new byte[512]));
        return t;
    }

    /** BigBlockEntity.saveAdditional of 1.x. */
    private static CompoundTag bigBlock(BlockPos pos, BlockState contained, int step, int ox, int oy, int oz, CompoundTag guest) {
        CompoundTag t = blockEntity(Legacy.BIG_BLOCK, pos);
        t.put("contained", step == 1 ? oldStateTag(contained) : stateTag(contained));
        t.putInt("step", step);
        t.putInt("ox", ox);
        t.putInt("oy", oy);
        t.putInt("oz", oz);
        if (guest != null) t.put("guest", guest);
        return t;
    }

    /** A container's data as 1.x kept it for a guest (BlockEntity.saveCustomOnly), holding one stack in slot 0. */
    private static CompoundTag guestWith(ServerLevel world, BlockState state, ItemStack stack) {
        BlockEntity be = ((net.minecraft.world.level.block.EntityBlock) state.getBlock()).newBlockEntity(BlockPos.ZERO, state);
        ((Container) be).setItem(0, stack);
        return be.saveCustomOnly(world.registryAccess());
    }

    private static byte[] water(int sx, int sy, int sz, int fx, int fy, int fz) {
        byte[] w = new byte[512];
        w[LegacyLayout.fluidIndex(sx, sy, sz)] = LegacyLayout.fluidByte(8, true, false);
        if (fx >= 0) w[LegacyLayout.fluidIndex(fx, fy, fz)] = LegacyLayout.fluidByte(5, false, false);
        return w;
    }

    private static CompoundTag hostTag(ServerLevel world) {
        return microHost(HOST, List.of(
                entry(0, 0, 0, 1, STONE, null),
                entry(0, 1, 0, 1, TORCH, null),
                entry(2, 0, 0, 2, PLANKS, null),
                entry(4, 4, 4, 4, GLASS, null),
                entry(0, 0, 2, 1, CHEST, guestWith(world, CHEST, new ItemStack(Items.DIAMOND, 3))),
                entry(5, 0, 1, 2, COBBLE, null)), // off the 1/4 grid: moves to (4, 0, 0)
                water(6, 0, 6, 7, 0, 6));
    }

    private static void platform(ServerLevel world, BlockPos host) {
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) world.setBlock(host.offset(dx, -1, dz), STONE, 3);
    }

    // ------------------------------------------------------------------ reading results

    private static BlockState at(LatticeWorld w, int k, int x, int y, int z) {
        LatticeWorld.At at = w.at(new Cell(k, x, y, z));
        return at == null ? Blocks.AIR.defaultBlockState() : at.state();
    }

    /** The state of the lattice cell at grid offset (mx, my, mz) of a host, for an entry of that size. */
    private static BlockState micro(LatticeWorld w, BlockPos host, int mx, int my, int mz, int size) {
        return at(w, LegacyLayout.microLattice(size), LegacyLayout.microCell(host.getX(), mx, size),
                LegacyLayout.microCell(host.getY(), my, size), LegacyLayout.microCell(host.getZ(), mz, size));
    }

    private static ItemStack slot0(LatticeWorld w, int k, int x, int y, int z) {
        LatticeWorld.At at = w.at(new Cell(k, x, y, z));
        BlockEntity be = at == null ? null : at.level().getBlockEntity(at.pos());
        return be instanceof Container c ? c.getItem(0) : ItemStack.EMPTY;
    }

    //#if MC >= 1.20.5
    private static ItemStack decode(ServerLevel world, ItemStack legacy) {
        RegistryOps<Tag> ops = world.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag saved = ItemStack.CODEC.encodeStart(ops, legacy).getOrThrow();
        boolean oldId = saved.toString().contains(Legacy.NAMESPACE + ":");
        ItemStack out = ItemStack.OPTIONAL_CODEC.parse(ops, saved).result().orElse(null);
        return oldId ? out : null;
    }
    //#else
    //$$ private static ItemStack decode(ServerLevel world, ItemStack legacy) {
    //$$     net.minecraft.nbt.CompoundTag saved = legacy.save(new net.minecraft.nbt.CompoundTag());
    //$$     boolean oldId = saved.toString().contains(Legacy.NAMESPACE + ":");
    //$$     ItemStack out = ItemStack.of(saved);
    //$$     return oldId ? out : null;
    //$$ }
    //#endif

    private static boolean is(ItemStack stack, Item item, int scale, int count) {
        return stack != null && stack.is(item) && ItemScale.of(stack) == scale && stack.getCount() == count
                && stack.get(Legacy.SCALED_BLOCK_DATA) == null;
    }

    // ------------------------------------------------------------------ phase 1

    @Override
    public void place(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            force(world, true);
        } else if (tick == 1) {
            // Parts place lattice content from tick 1: something small, so the area's levels exist early.
            check(w.place(-3, OX << 3, (OY + 8) << 3, OZ << 3, STONE, true) == null, "1/8 stone placed in the area");
            config();
        } else if (tick == 6) {
            platform(world, HOST);
            platform(world, DISK_HOST);
            items(world);
        } else if (tick == 8) {
            microHost(world, w);
        } else if (tick == 10) {
            bigBlocks(world, w);
        } else if (tick == 60) {
            // Left alone for 50 ticks: nothing popped off, the fluid ran as vanilla fluid.
            settled(w, "");
        } else if (tick == 400) {
            leaveOnDisk(world);
        } else if (tick == 440) {
            force(world, false);
        }
    }

    private static void config() {
        GBConfig c = GBConfig.INSTANCE;
        check(c.minLattice <= -3 && c.maxLattice >= 3 && c.splitsPerTick == 4096,
                "the run's config file was read (" + c.minLattice + ".." + c.maxLattice + ", " + c.splitsPerTick + " splits per tick)");
        GBConfig broken = new GBConfig();
        broken.minLattice = -9;
        broken.maxLattice = 0;
        broken.splitsPerTick = -5;
        broken.latticeChunksPerTick = 100000;
        broken.randomTickBudgetMs = -1;
        broken.sanitize();
        check(broken.minLattice == -5 && broken.maxLattice == 1 && broken.splitsPerTick == 0 && broken.latticeChunksPerTick == 256
                && broken.randomTickBudgetMs == 0, "out-of-range config values are clamped");
        check(java.nio.file.Files.exists(GBConfig.file()), "the config file exists (" + GBConfig.file() + ")");
    }

    private static void items(ServerLevel world) {
        ItemStack stone = decode(world, Legacy.legacyStack(Identifier.withDefaultNamespace("stone"), -3, 5));
        check(is(stone, Items.STONE, -3, 5), "a saved 1.x scaled block stack (stone, 1/8, x5) decodes as 5 stone of scale 1/8 (" + stone + ")");
        ItemStack big = decode(world, Legacy.legacyStack(Identifier.withDefaultNamespace("oak_log"), 2, 1));
        check(is(big, Items.OAK_LOG, 2, 1), "a saved 1.x 4x oak log decodes as an oak log of scale 4x (" + big + ")");
        ItemStack bucket = decode(world, Legacy.legacyStack(Identifier.withDefaultNamespace("water"), -1, 1));
        check(is(bucket, Items.WATER_BUCKET, -1, 1), "a saved 1.x 1/2 water block decodes as a water bucket of scale 1/2 (" + bucket + ")");
        ItemStack wand = decode(world, new ItemStack(Legacy.RESIZING_WAND));
        check(is(wand, GBItems.LATTICE_WAND, 0, 1), "a saved 1.x resizing wand decodes as the Lattice Wand (" + wand + ")");
        ItemStack gone = decode(world, Legacy.legacyStack(Identifier.fromNamespaceAndPath("gone_mod", "block"), -3, 1));
        check(gone == null || gone.isEmpty(), "a 1.x stack of a block that no longer exists decodes as nothing (" + gone + ")");
        ItemStack normal = new ItemStack(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ITEM)
                .getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,
                        Identifier.withDefaultNamespace("stone"))), 7, net.minecraft.core.component.DataComponentPatch.EMPTY);
        check(normal.is(Items.STONE) && normal.getCount() == 7 && ItemScale.of(normal) == 0, "ordinary stacks are untouched");
        // A chunk section reads its palette with this codec: a block that no longer exists is air there.
        var palette = BlockState.CODEC.mapResult(net.minecraft.util.ExtraCodecs.orElsePartial(Blocks.AIR.defaultBlockState()));
        BlockState gone1 = palette.parse(NbtOps.INSTANCE, net.minecraft.nbt.StringTag.valueOf(Legacy.MICRO_HOST)).resultOrPartial().orElse(null);
        BlockState gone2 = palette.parse(NbtOps.INSTANCE, oldStateTag(Blocks.STONE.defaultBlockState()).copy()).resultOrPartial().orElse(null);
        CompoundTag oldHost = new CompoundTag();
        oldHost.putString("Name", Legacy.BIG_BLOCK);
        BlockState gone3 = palette.parse(NbtOps.INSTANCE, oldHost).resultOrPartial().orElse(null);
        check(gone1 != null && gone1.isAir() && gone3 != null && gone3.isAir(),
                "a 1.x block in a chunk section reads as air (" + gone1 + ", " + gone3 + "; old-format stone " + gone2 + ")");
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.EAST);
        check(Migration.state(stateTag(TORCH)) == TORCH && Migration.state(stateTag(stairs)) == stairs
                        && Migration.state(oldStateTag(TORCH)) == TORCH && Migration.state(oldStateTag(stairs)) == stairs,
                "saved block states read back in today's format and in the {Name, Properties} format of 1.x's Minecraft");
        check(Migration.state(net.minecraft.nbt.StringTag.valueOf("gone_mod:block")).isAir() && Migration.state(null).isAir(),
                "a block that no longer exists reads as air");
    }

    private static void microHost(ServerLevel world, LatticeWorld w) {
        Migration.Stats s = Migration.convert(world, hostTag(world));
        check(s.hosts == 1 && s.blocks == 6 && s.fluids == 2 && s.moved == 1 && s.dropped == 0 && s.lost == 0,
                "a 1.x micro host converts: 6 entries and 2 fluid units placed, 1 moved onto the grid (" + s + ")");
        check(world.getBlockState(HOST).getBlock() == GBBlocks.SPLIT, "the host's world cell is a split cell (" + world.getBlockState(HOST) + ")");
        check(micro(w, HOST, 0, 0, 0, 1) == STONE, "entry of 1/8 at (0,0,0) is 1/8 stone (" + micro(w, HOST, 0, 0, 0, 1) + ")");
        check(micro(w, HOST, 0, 1, 0, 1) == TORCH, "entry of 1/8 at (0,1,0) is a 1/8 torch (" + micro(w, HOST, 0, 1, 0, 1) + ")");
        check(micro(w, HOST, 2, 0, 0, 2) == PLANKS, "entry of 1/4 at (2,0,0) is 1/4 planks (" + micro(w, HOST, 2, 0, 0, 2) + ")");
        check(micro(w, HOST, 4, 4, 4, 4) == GLASS, "entry of 1/2 at (4,4,4) is 1/2 glass (" + micro(w, HOST, 4, 4, 4, 4) + ")");
        check(micro(w, HOST, 0, 0, 2, 1) == CHEST, "entry of 1/8 at (0,0,2) is a 1/8 chest (" + micro(w, HOST, 0, 0, 2, 1) + ")");
        ItemStack in = slot0(w, -3, HOST.getX() << 3, HOST.getY() << 3, (HOST.getZ() << 3) + 2);
        check(in.is(Items.DIAMOND) && in.getCount() == 3, "the 1/8 chest holds its guest's 3 diamonds (" + in + ")");
        check(micro(w, HOST, 4, 0, 0, 2) == COBBLE, "the 1/4 entry off the grid at (5,0,1) moved to (4,0,0) (" + micro(w, HOST, 4, 0, 0, 2) + ")");
        BlockState source = micro(w, HOST, 6, 0, 6, 1), flow = micro(w, HOST, 7, 0, 6, 1);
        check(source == Blocks.WATER.defaultBlockState(), "the source unit at (6,0,6) is a 1/8 water source (" + source + ")");
        check(flow.getBlock() == Blocks.WATER && flow.getValue(LiquidBlock.LEVEL) == 3, "the flow unit of amount 5 at (7,0,6) is 1/8 water of level 3 (" + flow + ")");
        SelfTest.noViolations(w, new Box(HOST.getX() - 1, HOST.getY() - 1, HOST.getZ() - 1, HOST.getX() + 2, HOST.getY() + 2, HOST.getZ() + 2),
                "the octree is valid around the converted host");
        Migration.Stats again = Migration.convert(world, hostTag(world));
        check(again.blocks == 0 && again.fluids == 0 && again.dropped == 0 && again.lost == 0 && again.already == 8,
                "converting the same host again changes nothing (" + again + ")");
    }

    private static Cell bigCell(BlockPos master, int step) {
        LegacyLayout.BigCell c = LegacyLayout.bigCells(master.getX(), master.getY(), master.getZ(), step).get(0);
        return new Cell(step, c.x(), c.y(), c.z());
    }

    private static void bigBlocks(ServerLevel world, LatticeWorld w) {
        Migration.Stats s = Migration.convert(world, bigBlock(BIG4, GOLD, 2, 0, 0, 0, null));
        Cell c4 = bigCell(BIG4, 2);
        check(s.bigBlocks == 1 && s.blocks == 1 && s.moved == 0 && c4.x() << 2 == BIG4.getX() && at(w, 2, c4.x(), c4.y(), c4.z()) == GOLD,
                "a 1.x 4x gold block on the grid is a 4x gold block (" + s + ")");
        check(world.getBlockState(BIG4.offset(3, 3, 3)).getBlock() == GBBlocks.COVER && world.getBlockState(BIG4).getBlock() == GBBlocks.COVER,
                "its 64 world cells are covers (" + world.getBlockState(BIG4.offset(3, 3, 3)) + ")");

        s = Migration.convert(world, bigBlock(BIG2, BARREL, 1, 0, 0, 0, guestWith(world, BARREL, new ItemStack(Items.EMERALD, 9))));
        Cell c2 = bigCell(BIG2, 1);
        ItemStack in = slot0(w, 1, c2.x(), c2.y(), c2.z());
        check(s.blocks == 1 && at(w, 1, c2.x(), c2.y(), c2.z()) == BARREL && in.is(Items.EMERALD) && in.getCount() == 9,
                "a 1.x 2x barrel is a 2x barrel holding its guest's 9 emeralds (" + in + ")");

        s = Migration.convert(world, bigBlock(BIG_OFF, IRON, 1, 0, 0, 0, null));
        Cell off = bigCell(BIG_OFF, 1);
        check(s.blocks == 1 && s.moved == 1 && off.x() == BIG_OFF.getX() >> 1 && off.y() == BIG_OFF.getY() >> 1
                        && at(w, 1, off.x(), off.y(), off.z()) == IRON,
                "a 1.x 2x iron block off the 2x grid moved into the cell at its corner (" + s + ", " + off + ")");

        s = Migration.convert(world, bigBlock(BIG4.offset(1, 0, 0), GOLD, 2, 1, 0, 0, null));
        check(s.fillers == 1 && s.blocks == 0 && s.dropped == 0, "a 1.x filler cell converts to nothing (" + s + ")");

        // No room: stone all around the old 2x2x2 volume, in every 2x cell it touches.
        for (int dx = -1; dx <= 2; dx++)
            for (int dy = -1; dy <= 2; dy++)
                for (int dz = -1; dz <= 2; dz++) {
                    boolean inside = dx >= 0 && dx <= 1 && dy >= 0 && dy <= 1 && dz >= 0 && dz <= 1;
                    if (!inside) world.setBlock(BIG_BLOCKED.offset(dx, dy, dz), STONE, 3);
                }
        s = Migration.convert(world, bigBlock(BIG_BLOCKED, EMERALD, 1, 0, 0, 0, null));
        List<ItemEntity> drops = world.getEntitiesOfClass(ItemEntity.class, new AABB(BIG_BLOCKED).inflate(2.0D),
                e -> e.getItem().is(Items.EMERALD_BLOCK));
        check(s.dropped == 1 && s.blocks == 0 && drops.size() == 1 && ItemScale.of(drops.get(0).getItem()) == 1,
                "a 1.x 2x emerald block with no room on the grid lies there as a 2x emerald block item (" + s + ", " + drops.size() + " item(s))");
        SelfTest.noViolations(w, new Box(BIG4.getX() - 2, OY - 2, OZ - 2, BIG_BLOCKED.getX() + 4, OY + 6, OZ + 6),
                "the octree is valid around the converted big blocks");
    }

    /** What phase 1 converted directly, later. */
    private static void settled(LatticeWorld w, String when) {
        check(micro(w, HOST, 0, 0, 0, 1) == STONE && micro(w, HOST, 0, 1, 0, 1) == TORCH && micro(w, HOST, 2, 0, 0, 2) == PLANKS
                        && micro(w, HOST, 4, 4, 4, 4) == GLASS && micro(w, HOST, 0, 0, 2, 1) == CHEST && micro(w, HOST, 4, 0, 0, 2) == COBBLE,
                "the converted host's blocks are all there" + when + " (torch " + micro(w, HOST, 0, 1, 0, 1) + ")");
        ItemStack in = slot0(w, -3, HOST.getX() << 3, HOST.getY() << 3, (HOST.getZ() << 3) + 2);
        check(in.is(Items.DIAMOND) && in.getCount() == 3, "the 1/8 chest still holds 3 diamonds" + when + " (" + in + ")");
        BlockState source = micro(w, HOST, 6, 0, 6, 1), next = micro(w, HOST, 5, 0, 6, 1);
        check(source == Blocks.WATER.defaultBlockState() && next.getBlock() == Blocks.WATER && next.getValue(LiquidBlock.LEVEL) == 1,
                "the converted water source is there and flows as vanilla water" + when + " (" + source + ", next to it " + next + ")");
        Cell c4 = bigCell(BIG4, 2), c2 = bigCell(BIG2, 1);
        ItemStack barrel = slot0(w, 1, c2.x(), c2.y(), c2.z());
        check(at(w, 2, c4.x(), c4.y(), c4.z()) == GOLD && barrel.is(Items.EMERALD) && barrel.getCount() == 9,
                "the converted 4x gold block and the 2x barrel with 9 emeralds are there" + when);
    }

    /** 1.x stacks in a real chest, saved with the world. */
    private static void leaveOnDisk(ServerLevel world) {
        world.setBlock(DISK_CHEST, CHEST, 3);
        boolean ok = world.getBlockEntity(DISK_CHEST) instanceof Container;
        if (ok) {
            Container c = (Container) world.getBlockEntity(DISK_CHEST);
            c.setItem(0, Legacy.legacyStack(Identifier.withDefaultNamespace("stone"), -3, 5));
            c.setItem(1, new ItemStack(Legacy.RESIZING_WAND));
            c.setItem(2, Legacy.legacyStack(Identifier.withDefaultNamespace("oak_log"), 2, 2));
            ok = c.getItem(0).is(Legacy.SCALED_BLOCK) && c.getItem(1).is(Legacy.RESIZING_WAND);
        }
        check(ok, "a chest holds 1.x stacks for the restart");
    }

    /**
     * Writes 1.x block entities into a chunk's saved data, as a 1.x world has
     * them on disk (their blocks need no fixture: an unknown block reads as
     * air). The chunk must not be loaded; it then loads through the normal
     * path. (A live chunk can't carry them: vanilla drops a block entity it
     * doesn't know when it saves the chunk.)
     */
    private static boolean writeToDisk(ServerLevel world, BlockPos in, List<CompoundTag> blockEntities) {
        net.minecraft.world.level.ChunkPos chunkPos = net.minecraft.world.level.ChunkPos.containing(in);
        if (world.getChunkSource().getChunkNow(chunkPos.x(), chunkPos.z()) != null) return false;
        CompoundTag chunk = world.getChunkSource().chunkMap.read(chunkPos).join().orElse(null);
        if (chunk == null) return false;
        ListTag list = chunk.getListOrEmpty("block_entities");
        for (CompoundTag be : blockEntities) list.add(list.size(), be);
        chunk.put("block_entities", list);
        world.getChunkSource().chunkMap.write(chunkPos, chunk).join();
        return true;
    }

    // ------------------------------------------------------------------ phase 2

    @Override
    public void verify(MinecraftServer server, ServerLevel world, LatticeWorld w, int tick) {
        if (tick == 0) {
            boolean host = writeToDisk(world, DISK_HOST, List.of(microHost(DISK_HOST, List.of(
                    entry(0, 0, 0, 1, STONE, null),
                    entry(2, 0, 0, 1, CHEST, guestWith(world, CHEST, new ItemStack(Items.GOLD_INGOT, 4))),
                    entry(4, 0, 0, 4, GLASS, null),
                    entry(1, 0, 0, 1, Blocks.OAK_STAIRS.defaultBlockState(), null)), water(6, 0, 6, -1, 0, 0))));
            boolean big = writeToDisk(world, DISK_BIG, List.of(bigBlock(DISK_BIG, GOLD, 1, 0, 0, 0, null),
                    bigBlock(DISK_BIG.offset(1, 1, 1), GOLD, 1, 1, 1, 1, null)));
            check(host && big, "1.x block entities written into the saved chunks, which are not loaded yet");
        } else if (tick == 2) {
            force(world, true);
        } else if (tick == 30) {
            check(Migration.total.hosts >= 1 && Migration.total.bigBlocks >= 1 && Migration.total.fillers >= 1,
                    "the chunk read from disk handed its 1.x block entities to the migration (" + Migration.total + ")");
            check(micro(w, DISK_HOST, 0, 0, 0, 1) == STONE && micro(w, DISK_HOST, 2, 0, 0, 1) == CHEST && micro(w, DISK_HOST, 4, 0, 0, 4) == GLASS
                            && micro(w, DISK_HOST, 1, 0, 0, 1) == Blocks.OAK_STAIRS.defaultBlockState(),
                    "the saved micro host's entries are lattice blocks (" + micro(w, DISK_HOST, 0, 0, 0, 1) + ", " + micro(w, DISK_HOST, 2, 0, 0, 1)
                            + ", " + micro(w, DISK_HOST, 4, 0, 0, 4) + ")");
            ItemStack in = slot0(w, -3, (DISK_HOST.getX() << 3) + 2, DISK_HOST.getY() << 3, DISK_HOST.getZ() << 3);
            check(in.is(Items.GOLD_INGOT) && in.getCount() == 4, "its 1/8 chest holds the guest's 4 gold ingots (" + in + ")");
            BlockState water = micro(w, DISK_HOST, 6, 0, 6, 1);
            check(water == Blocks.WATER.defaultBlockState(), "its water source unit is a 1/8 water source (" + water + ")");
            check(world.getBlockState(DISK_HOST).getBlock() == GBBlocks.SPLIT, "its world cell is a split cell (" + world.getBlockState(DISK_HOST) + ")");
            Cell big = bigCell(DISK_BIG, 1);
            check(at(w, 1, big.x(), big.y(), big.z()) == GOLD && world.getBlockState(DISK_BIG.offset(1, 1, 1)).getBlock() == GBBlocks.COVER,
                    "the saved big block is a 2x gold block over covers (" + at(w, 1, big.x(), big.y(), big.z()) + ")");
            LevelChunk chunk = world.getChunkAt(DISK_HOST);
            check(chunk.getBlockEntityNbt(DISK_HOST) == null && world.getChunkAt(DISK_BIG).getBlockEntityNbt(DISK_BIG) == null
                            && chunk.isUnsaved(), "the 1.x block entities are gone from the chunks, which will be saved again");
            Container c = world.getBlockEntity(DISK_CHEST) instanceof Container cc ? cc : null;
            check(c != null && is(c.getItem(0), Items.STONE, -3, 5) && is(c.getItem(1), GBItems.LATTICE_WAND, 0, 1)
                            && is(c.getItem(2), Items.OAK_LOG, 2, 2),
                    "the chest's 1.x stacks loaded as 5 stone of 1/8, the Lattice Wand and 2 oak logs of 4x ("
                            + (c == null ? null : c.getItem(0) + ", " + c.getItem(1) + ", " + c.getItem(2)) + ")");
            settled(w, " after the restart");
            SelfTest.noViolations(w, new Box(OX - 2, OY - 2, OZ - 2, OX + 40, OY + 10, OZ + 24), "the octree is valid around all converted content");
        } else if (tick == 40) {
            force(world, false);
        }
    }
}
