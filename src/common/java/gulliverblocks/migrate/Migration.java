package gulliverblocks.migrate;

import gulliverblocks.GulliverBlocks;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import gulliverblocks.migrate.LegacyLayout.BigCell;
import gulliverblocks.migrate.LegacyLayout.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
//#if MC >= 1.20.5
import net.minecraft.util.ProblemReporter;
//#endif
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//#if MC >= 1.21.2
import net.minecraft.world.item.component.TypedEntityData;
//#else
//$$
//#endif
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//#if MC >= 1.21.2
import net.minecraft.world.level.storage.TagValueInput;
//#else
//$$
//#endif
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Migration of Lilliput Unbound 1.x worlds (DESIGN.md 18, D170-D175).
 *
 * 1.x kept scaled blocks in two block entities. In 2.x neither block
 * exists, so their cells load as air; the block entities are taken out of
 * every chunk as it is read from disk ({@link #onChunkRead}) and replayed
 * into the lattices by the end of that tick ({@link #tick}):
 * <ul>
 * <li>{@code micro_host}: each entry (edge 1, 2 or 4 eighths) becomes a real
 *     block of lattice -3, -2 or -1 with its block entity data; each fluid
 *     unit a lattice -3 water or lava block (source or flow).</li>
 * <li>{@code big_block}: the master becomes a block of lattice 1, 2 or 3
 *     (its world cells become covers through the octree); fillers carry
 *     nothing and are dropped.</li>
 * </ul>
 * Whatever can't be placed (its lattice is disabled, or the spot is taken)
 * is dropped there as a scaled item that never despawns, so nothing is
 * lost. A block that is already where it belongs counts as done, which
 * makes a second run over the same chunk (a crash before the chunk was
 * saved again) harmless.
 */
public final class Migration {
    private record Pending(ServerLevel level, CompoundTag tag) {
    }

    private static final ConcurrentLinkedQueue<Pending> QUEUE = new ConcurrentLinkedQueue<>();

    /** What one run converted; {@link #total} is the sum since the server started. */
    public static final class Stats {
        public int hosts, bigBlocks, fillers, blocks, fluids, moved, dropped, lost, already;

        void add(Stats o) {
            hosts += o.hosts;
            bigBlocks += o.bigBlocks;
            fillers += o.fillers;
            blocks += o.blocks;
            fluids += o.fluids;
            moved += o.moved;
            dropped += o.dropped;
            lost += o.lost;
            already += o.already;
        }

        boolean any() {
            return hosts + bigBlocks + fillers > 0;
        }

        @Override
        public String toString() {
            return hosts + " micro host(s), " + bigBlocks + " big block(s), " + fillers + " filler(s): " + blocks + " block(s) and " + fluids
                    + " fluid cell(s) placed (" + moved + " moved onto the grid, " + already + " already there), " + dropped
                    + " dropped as items, " + lost + " lost";
        }
    }

    public static final Stats total = new Stats();

    private Migration() {}

    public static boolean isLegacy(CompoundTag blockEntity) {
        String id = blockEntity.getStringOr("id", "");
        return id.equals(Legacy.MICRO_HOST) || id.equals(Legacy.BIG_BLOCK);
    }

    /**
     * SerializableChunkData.read: the chunk's saved block entities, before
     * vanilla turns them into block entities (it would skip the unknown 1.x
     * ones with a warning each).
     */
    public static void onChunkRead(ServerLevel level, List<CompoundTag> blockEntities) {
        if (blockEntities.isEmpty() || level instanceof LatticeLevel) return;
        boolean found = false;
        for (CompoundTag tag : blockEntities) {
            if (!isLegacy(tag)) continue;
            QUEUE.add(new Pending(level, tag.copy()));
            found = true;
        }
        if (!found) return;
        try {
            blockEntities.removeIf(Migration::isLegacy);
        } catch (UnsupportedOperationException e) {
            // An immutable list: vanilla skips them itself.
        }
    }

    /** Converts everything queued (server thread: tick start, tick end, server stopping). */
    public static void tick() {
        if (QUEUE.isEmpty()) return;
        Stats run = new Stats();
        Pending p;
        while ((p = QUEUE.poll()) != null) {
            try {
                run.add(convert(p.level(), p.tag()));
            } catch (RuntimeException e) {
                GulliverBlocks.LOGGER.error("Couldn't convert a Lilliput Unbound 1.x block entity {}", p.tag(), e);
            }
        }
        if (run.any()) GulliverBlocks.LOGGER.info("Converted Lilliput Unbound 1.x content: {}", run);
    }

    /** Converts one saved 1.x block entity (its {@code x}, {@code y}, {@code z} say where) into lattice content, now. */
    public static Stats convert(ServerLevel world, CompoundTag tag) {
        Stats s = new Stats();
        BlockPos pos = new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
        String id = tag.getStringOr("id", "");
        LatticeWorld w = LatticeWorld.of(world);
        if (id.equals(Legacy.MICRO_HOST)) microHost(world, w, pos, tag, s);
        else if (id.equals(Legacy.BIG_BLOCK)) bigBlock(world, w, pos, tag, s);
        else return s;
        // The chunk is saved again without the 1.x block entity even when nothing was written into it.
        world.getChunkAt(pos).markUnsaved();
        total.add(s);
        return s;
    }

    // ------------------------------------------------------------------ micro host

    private static void microHost(ServerLevel world, LatticeWorld w, BlockPos host, CompoundTag tag, Stats s) {
        s.hosts++;
        ListTag list = tag.getListOrEmpty("entries");
        List<Entry> entries = new ArrayList<>();
        List<CompoundTag> tags = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompoundOrEmpty(i);
            entries.add(new Entry(e.getByteOr("x", (byte) 0), e.getByteOr("y", (byte) 0), e.getByteOr("z", (byte) 0),
                    LegacyLayout.microSize(e.getByteOr("s", (byte) 1))));
            tags.add(e);
        }
        Entry[] settled = LegacyLayout.settle(entries);
        for (int i = 0; i < settled.length; i++) {
            CompoundTag e = tags.get(i);
            Entry was = entries.get(i), at = settled[i];
            BlockState state = state(e.get("state"));
            if (state.isAir()) {
                s.lost++; // its block is gone (a removed mod)
                continue;
            }
            CompoundTag guest = e.getCompound("guest").orElse(null);
            int k = LegacyLayout.microLattice(was.size());
            double edge = was.size() / 8.0D;
            double cx = host.getX() + was.x() / 8.0D + edge / 2, cy = host.getY() + was.y() / 8.0D, cz = host.getZ() + was.z() / 8.0D + edge / 2;
            if (at == null) {
                drop(world, state, guest, k, cx, cy, cz, s);
                continue;
            }
            Cell cell = new Cell(k, LegacyLayout.microCell(host.getX(), at.x(), at.size()), LegacyLayout.microCell(host.getY(), at.y(), at.size()),
                    LegacyLayout.microCell(host.getZ(), at.z(), at.size()));
            if (!block(world, w, cell, state, guest, s)) drop(world, state, guest, k, cx, cy, cz, s);
            else if (!at.equals(was)) s.moved++;
        }
        boolean[] taken = LegacyLayout.occupied(settled);
        fluid(w, host, tag.getIntArray("water").orElse(null), Blocks.WATER.defaultBlockState(), taken, s);
        fluid(w, host, tag.getIntArray("lava").orElse(null), Blocks.LAVA.defaultBlockState(), taken, s);
    }

    private static void fluid(LatticeWorld w, BlockPos host, int @Nullable [] packed, BlockState source, boolean[] taken, Stats s) {
        if (packed == null) return;
        byte[] units = LegacyLayout.unpackFluid(packed);
        for (int y = 0; y < 8; y++) {
            for (int z = 0; z < 8; z++) {
                for (int x = 0; x < 8; x++) {
                    int i = LegacyLayout.fluidIndex(x, y, z);
                    int level = LegacyLayout.fluidLevel(units[i]);
                    if (level < 0 || taken[i]) continue;
                    BlockState state = source.setValue(LiquidBlock.LEVEL, level);
                    Cell cell = new Cell(-3, (host.getX() << 3) + x, (host.getY() << 3) + y, (host.getZ() << 3) + z);
                    Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
                    // Anything already there is either this fluid from an earlier run or a block that took its place.
                    boolean empty = (info.kind() == Kind.COVERED || info.kind() == Kind.REAL) && info.state().isAir();
                    if (!empty) {
                        s.already++;
                        continue;
                    }
                    if (w.placeQuiet(cell.k(), cell.x(), cell.y(), cell.z(), state, false) == null) s.fluids++;
                    else s.lost++;
                }
            }
        }
    }

    // ------------------------------------------------------------------ big block

    private static void bigBlock(ServerLevel world, LatticeWorld w, BlockPos pos, CompoundTag tag, Stats s) {
        if (tag.getIntOr("ox", 0) != 0 || tag.getIntOr("oy", 0) != 0 || tag.getIntOr("oz", 0) != 0) {
            s.fillers++; // only says where its master is
            return;
        }
        s.bigBlocks++;
        BlockState state = state(tag.get("contained"));
        if (state.isAir()) {
            s.lost++;
            return;
        }
        int step = Math.max(1, Math.min(3, tag.getIntOr("step", 1)));
        CompoundTag guest = tag.getCompound("guest").orElse(null);
        List<BigCell> cells = LegacyLayout.bigCells(pos.getX(), pos.getY(), pos.getZ(), step);
        for (int i = 0; i < cells.size(); i++) {
            BigCell c = cells.get(i);
            if (block(world, w, new Cell(step, c.x(), c.y(), c.z()), state, guest, s)) {
                if (i > 0 || (c.x() << step) != pos.getX() || (c.y() << step) != pos.getY() || (c.z() << step) != pos.getZ()) s.moved++;
                return;
            }
        }
        double half = (1 << step) / 2.0D;
        drop(world, state, guest, step, pos.getX() + half, pos.getY(), pos.getZ() + half, s);
    }

    // ------------------------------------------------------------------ shared

    /**
     * A saved block state (a name alone or a compound, as the codec of the day wrote it). A block that no longer
     * exists reads as air, like everywhere else in a chunk.
     */
    public static BlockState state(@Nullable Tag tag) {
        if (tag == null) return Blocks.AIR.defaultBlockState();
        // 1.x ran on 26.1/26.2, whose codec wrote {Name, Properties} (26.3 writes a name or {id, properties});
        // vanilla's data fixers never see a mod's own fields, so the old form is read here.
        if (tag instanceof CompoundTag c && c.contains("Name")) return oldState(c);
        return BlockState.CODEC.parse(NbtOps.INSTANCE, tag).result().orElse(Blocks.AIR.defaultBlockState());
    }

    private static BlockState oldState(CompoundTag tag) {
        Identifier id = Identifier.tryParse(tag.getStringOr("Name", ""));
        Block block = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.AIR);
        BlockState state = block.defaultBlockState();
        CompoundTag properties = tag.getCompoundOrEmpty("Properties");
        for (String name : properties.keySet()) {
            Property<?> property = block.getStateDefinition().getProperty(name);
            if (property != null) state = with(state, property, properties.getStringOr(name, ""));
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    /** Puts a block into a lattice cell without disturbing what is there; true when it is there afterwards. */
    private static boolean block(ServerLevel world, LatticeWorld w, Cell cell, BlockState state, @Nullable CompoundTag guest, Stats s) {
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() == Kind.REAL && info.state() == state) {
            s.already++;
            return true;
        }
        if (w.placeQuiet(cell.k(), cell.x(), cell.y(), cell.z(), state, false) != null) return false;
        s.blocks++;
        if (guest != null && !guest.isEmpty()) {
            LatticeWorld.At at = w.at(cell);
            BlockEntity be = at == null ? null : at.level().getBlockEntity(at.pos());
            if (be != null) {
                // 1.x saved its guests with saveCustomOnly.
                be.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, world.registryAccess(), guest));
                be.setChanged();
            }
        }
        return true;
    }

    /** The block as a scaled item lying where it stood, with its block entity data, never despawning. */
    private static void drop(ServerLevel world, BlockState state, @Nullable CompoundTag guest, int k, double x, double y, double z, Stats s) {
        Item item = Legacy.itemOf(state.getBlock());
        if (item == Items.AIR) {
            s.lost++;
            return;
        }
        ItemStack stack = ItemScale.with(new ItemStack(item), k);
        if (guest != null && !guest.isEmpty() && state.getBlock() instanceof EntityBlock eb) {
            BlockEntity be = eb.newBlockEntity(BlockPos.containing(x, y, z), state);
            if (be != null) stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(be.getType(), guest.copy()));
        }
        ItemEntity entity = new ItemEntity(world, x, y, z, stack, 0.0D, 0.0D, 0.0D);
        entity.setUnlimitedLifetime();
        world.addFreshEntity(entity);
        s.dropped++;
    }
}
