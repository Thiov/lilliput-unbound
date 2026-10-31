package gulliverblocks.hands;

import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A hit on a block of any lattice (DESIGN.md 9.1): the world hit point and
 * face, plus the lattice k and the lattice-k position of the hit block. The
 * {@link BlockHitResult} part carries the world location, the face and the
 * lattice-k position as its block position, so consumers that only know
 * {@code BlockHitResult} still see a position and face.
 */
public final class LatticeBlockHitResult extends BlockHitResult {
    private final Cell cell;

    public LatticeBlockHitResult(Vec3 location, Direction face, Cell cell, boolean inside) {
        super(location, face, new BlockPos(cell.x(), cell.y(), cell.z()), inside);
        this.cell = cell;
    }

    public int lattice() {
        return cell.k();
    }

    /** The hit block's cell (lattice k, lattice-k position). */
    public Cell cell() {
        return cell;
    }
}
