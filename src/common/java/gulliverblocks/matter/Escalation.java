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
 * instead of refusing (DESIGN.md Appendix B): bone meal (a finer item on a
 * coarser plant applies with chance x v, v = 8^(-gap)) and fire (a finer
 * fire next to a flammable coarser owner sets it on fire at its own lattice
 * with vanilla's burn chance x a, a = 4^(-gap)).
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

    /**
     * A fire ticking in a fine lattice (FireBlock.tick, where fire may spread):
     * each cover next to it whose owner burns may catch fire, with vanilla's
     * odds for that face times the face area ratio. The owner then burns
     * away into fire in its own lattice, like vanilla's burn-out.
     */
    public static void fireTick(ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level instanceof LatticeLevel l) || l.lattice() >= 0) return;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            BlockPos n = pos.relative(d);
            BlockState st = level.getBlockState(n);
            if (st.getBlock() != GBBlocks.COVER) continue;
            Owner o = owner(level, n, st);
            if (o == null) continue;
            int odds = ((gulliverblocks.mixin.FireBlockAccessor) net.minecraft.world.level.block.Blocks.FIRE).gb$burnOdds(o.at().state());
            if (odds <= 0) continue;
            int chance = d.getAxis() == net.minecraft.core.Direction.Axis.Y ? 250 : 300;
            if (random.nextInt(chance) >= odds || random.nextDouble() >= Math.scalb(1.0D, -2 * o.gap())) continue;
            net.minecraft.world.level.Level ol = (net.minecraft.world.level.Level) o.at().level();
            BlockPos op = o.at().pos();
            if (ol.isRainingAt(op)) ol.removeBlock(op, false);
            else ol.setBlockAndUpdate(op, net.minecraft.world.level.block.BaseFireBlock.getState(ol, op));
        }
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
