package gulliverblocks.matter;

import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Fluid volume across lattices (DESIGN.md 6.5, D31).
 *
 * Taking fluid from a coarser source through its slice (a bucket or a
 * dispenser in a fine lattice) consumes it: the coarse source is split into
 * its fine sources and the one taken is removed, so the rest stays and
 * flows by vanilla rules. This is one rule for every fluid, renewable or not
 * (D73); for lava it is what keeps a coarse source from being a free supply.
 *
 * Slices of a coarse fluid make fine fluid flow out of them: a fine block
 * changing next to a fluid slice schedules the slice's fluid tick, and a
 * fluid tick at a cover spreads from it without ever rewriting the cover
 * (MixinFlowingFluid). Slices count as sources only where the coarse cell is
 * one (Seams.sliceProps), so whether they multiply is the fluid's own
 * vanilla rule: water does, lava doesn't (D70).
 */
public final class FluidMatter {
    private FluidMatter() {}

    /**
     * BucketPickup on a cover: a bucket or dispenser takes one source of its
     * own lattice out of the coarser source the cover slices. A big (k &gt; 0)
     * source first becomes the normal sources it is made of (D153).
     */
    public static ItemStack pickup(LevelAccessor level, BlockPos pos, BlockState marker) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl) || marker.getBlock() != GBBlocks.COVER) return ItemStack.EMPTY;
        LatticeLevel l = sl instanceof LatticeLevel ll ? ll : null;
        // a coarse lattice takes its own big cells whole, never slices of bigger ones
        if (l != null && l.lattice() > 0) return ItemStack.EMPTY;
        FluidState presented = marker.getFluidState();
        if (presented.isEmpty() || !presented.isSource()) return ItemStack.EMPTY;
        LatticeWorld w = LatticeWorld.of(sl);
        Cell c = l == null ? new Cell(0, pos.getX(), pos.getY(), pos.getZ())
                : new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        if (info.kind() != Kind.COVERED) return ItemStack.EMPTY;
        FluidState owner = info.state().getFluidState();
        if (!owner.isSource() || !owner.getType().isSame(presented.getType())) return ItemStack.EMPTY;
        Item bucket = owner.getType().getBucket();
        if (bucket == Items.AIR) return ItemStack.EMPTY;
        if (info.owner().k() > 0) {
            Cell taken = c.ancestor(0);
            unpack(w, info.owner(), info.state(), c.k() == 0 ? taken : null);
            if (c.k() == 0) return new ItemStack(bucket);
            info = w.classify(c.k(), c.x(), c.y(), c.z());
            if (info.kind() != Kind.COVERED || info.owner().k() != 0) return ItemStack.EMPTY;
        }
        for (int j = info.owner().k(); j > c.k(); j--) w.octree().split(c.ancestor(j), info.state());
        if (w.remove(c.k(), c.x(), c.y(), c.z()) != null) return ItemStack.EMPTY;
        return new ItemStack(bucket);
    }

    /**
     * A big source block becomes the 8^k normal sources of the same volume
     * (the octree never splits big blocks); {@code skip}, when given, stays
     * empty: the one that was taken.
     */
    private static void unpack(LatticeWorld w, Cell big, BlockState source, @org.jspecify.annotations.Nullable Cell skip) {
        w.octree().removeBig(big);
        gulliverblocks.lattice.octree.CellStore.Box vol = big.box();
        for (int x = vol.minX(); x < vol.maxX(); x++)
            for (int y = vol.minY(); y < vol.maxY(); y++)
                for (int z = vol.minZ(); z < vol.maxZ(); z++) {
                    if (skip != null && skip.x() == x && skip.y() == y && skip.z() == z) continue;
                    w.place(0, x, y, z, source, false);
                }
    }

    /** A cover in a fine lattice saw a neighbour change: if it presents fluid, that fluid may now flow out of it. */
    public static void wake(Level level, BlockPos pos, BlockState marker) {
        if (!(level instanceof LatticeLevel l) || l.lattice() >= 0 || marker.getBlock() != GBBlocks.COVER) return;
        FluidState f = marker.getFluidState();
        if (f.isEmpty() || l.isBand(pos.getX(), pos.getY(), pos.getZ())) return;
        if (!l.getFluidTicks().hasScheduledTick(pos, f.getType())) l.scheduleTick(pos, f.getType(), f.getType().getTickDelay(l));
    }

    /**
     * Whether the cell at {@code pos} of a fine lattice is the surface film of a coarser water source (D422): a cover
     * presenting a thin flowing slice of water over a slice that is a water source. For what sits on water (lily pads,
     * frogspawn, D425) the film is the source body's top: they lie on it and go above it.
     */
    public static boolean sourceFilm(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        if (!(level instanceof LatticeLevel l) || l.lattice() >= 0) return false;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() != GBBlocks.COVER) return false;
        FluidState f = state.getFluidState();
        if (f.isEmpty() || f.isSource() || f.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING)
                || f.getAmount() >= 5 || !f.is(net.minecraft.tags.FluidTags.WATER)) return false;
        FluidState below = level.getFluidState(pos.below());
        return below.isSource() && below.getType().isSame(f.getType());
    }

    /**
     * A fine lattice's chunk starts ticking: every cover in it that presents fluid wakes (D424), as if it had just been
     * placed. A slice with nothing owned beside it to flow into ticks once and does nothing.
     */
    public static void wakeChunk(LatticeLevel l, net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (l.lattice() >= 0) return;
        java.util.function.Predicate<BlockState> fluidCover = s -> s.getBlock() == GBBlocks.COVER && s.getValue(gulliverblocks.block.LatticeMarkerBlock.FLUID) != 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int bx = chunk.getPos().getMinBlockX(), bz = chunk.getPos().getMinBlockZ();
        for (int si = 0; si < chunk.getSectionsCount(); si++) {
            net.minecraft.world.level.chunk.LevelChunkSection section = chunk.getSection(si);
            if (section.hasOnlyAir() || !section.maybeHas(fluidCover)) continue;
            int by = chunk.getSectionYFromSectionIndex(si) << 4;
            if (l.isBandSection(by >> 4)) continue;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        BlockState st = section.getBlockState(x, y, z);
                        if (fluidCover.test(st)) wake(l, m.set(bx + x, by + y, bz + z).immutable(), st);
                    }
        }
    }
}
