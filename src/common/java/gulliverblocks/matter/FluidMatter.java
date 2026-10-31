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

    /** BucketPickup on a marker: a fine lattice takes one fine source from the coarser source it slices. */
    public static ItemStack pickup(LevelAccessor level, BlockPos pos, BlockState marker) {
        if (!(level instanceof LatticeLevel l) || l.lattice() >= 0 || marker.getBlock() != GBBlocks.COVER) return ItemStack.EMPTY;
        FluidState presented = marker.getFluidState();
        if (presented.isEmpty() || !presented.isSource()) return ItemStack.EMPTY;
        LatticeWorld w = LatticeWorld.of(l);
        Cell c = new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        // Big (k > 0) fluid blocks aren't split by the octree; their slices can't be taken from (yet).
        if (info.kind() != Kind.COVERED || info.owner().k() > 0) return ItemStack.EMPTY;
        FluidState owner = info.state().getFluidState();
        if (!owner.isSource() || !owner.getType().isSame(presented.getType())) return ItemStack.EMPTY;
        Item bucket = owner.getType().getBucket();
        if (bucket == Items.AIR) return ItemStack.EMPTY;
        for (int j = info.owner().k(); j > c.k(); j--) w.octree().split(c.ancestor(j), info.state());
        if (w.remove(c.k(), c.x(), c.y(), c.z()) != null) return ItemStack.EMPTY;
        return new ItemStack(bucket);
    }

    /** A cover in a fine lattice saw a neighbour change: if it presents fluid, that fluid may now flow out of it. */
    public static void wake(Level level, BlockPos pos, BlockState marker) {
        if (!(level instanceof LatticeLevel l) || l.lattice() >= 0 || marker.getBlock() != GBBlocks.COVER) return;
        FluidState f = marker.getFluidState();
        if (f.isEmpty() || l.isBand(pos.getX(), pos.getY(), pos.getZ())) return;
        if (!l.getFluidTicks().hasScheduledTick(pos, f.getType())) l.scheduleTick(pos, f.getType(), f.getType().getTickDelay(l));
    }
}
