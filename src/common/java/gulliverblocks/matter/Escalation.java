package gulliverblocks.matter;

import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Writes from a finer lattice into a coarser owner that Appendix B forwards
 * instead of refusing (DESIGN.md Appendix B). Built: bone meal (a finer
 * item on a coarser plant applies with chance x v, v = 8^(-gap)). Open:
 * fire spread into covers (chance x a), which needs per-loader hooks.
 */
public final class Escalation {
    private Escalation() {}

    /** The coarser owner of a cover in a fine lattice, its gap, and where it lives. */
    private record Owner(LatticeWorld.At at, int gap) {
    }

    private static @Nullable Owner owner(LevelReader level, BlockPos pos, BlockState marker) {
        if (!(level instanceof LatticeLevel l) || l.lattice() >= 0 || marker.getBlock() != GBBlocks.COVER) return null;
        LatticeWorld w = LatticeWorld.of(l);
        Cell c = new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        if (info.kind() != Kind.COVERED || info.state().isAir()) return null;
        LatticeWorld.At at = w.ownerOf(c);
        return at == null ? null : new Owner(at, info.owner().k() - c.k());
    }

    public static boolean bonemealTarget(LevelReader level, BlockPos pos, BlockState marker, BonemealSource source) {
        Owner o = owner(level, pos, marker);
        return o != null && o.at().state().getBlock() instanceof BonemealableBlock b && b.isValidBonemealTarget(o.at().level(), o.at().pos(), o.at().state(), source);
    }

    public static boolean bonemealSuccess(LevelReader level, RandomSource random, BlockPos pos, BlockState marker, BonemealSource source) {
        Owner o = owner(level, pos, marker);
        if (o == null || !(o.at().state().getBlock() instanceof BonemealableBlock b)) return false;
        return random.nextDouble() < Math.scalb(1.0D, -3 * o.gap()) && b.isBonemealSuccess(o.at().level(), random, o.at().pos(), o.at().state(), source);
    }

    public static void bonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState marker, BonemealSource source) {
        Owner o = owner(level, pos, marker);
        if (o != null && o.at().state().getBlock() instanceof BonemealableBlock b && o.at().level() instanceof ServerLevel ol) {
            b.performBonemeal(ol, random, o.at().pos(), o.at().state(), source);
        }
    }
}
