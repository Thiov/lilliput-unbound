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
//#if MC >= 26.3
import net.minecraft.world.level.block.BonemealSource;
//#endif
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
        int k = level instanceof LatticeLevel l ? l.lattice() : 0;
        if (k > 0) return;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            BlockPos n = pos.relative(d);
            BlockState st = level.getBlockState(n);
            if (st.getBlock() == GBBlocks.SPLIT) {
                intoSplit(level, n, d.getOpposite(), d.getAxis() == net.minecraft.core.Direction.Axis.Y ? 250 : 300, random);
                continue;
            }
            if (k == 0 || st.getBlock() != GBBlocks.COVER) continue;
            Owner o = owner(level, n, st);
            if (o == null) continue;
            int odds = burnOdds(o.at().state());
            if (odds <= 0) continue;
            int chance = d.getAxis() == net.minecraft.core.Direction.Axis.Y ? 250 : 300;
            if (random.nextInt(chance) >= odds || random.nextDouble() >= Math.scalb(1.0D, -2 * o.gap())) continue;
            net.minecraft.world.level.Level ol = (net.minecraft.world.level.Level) o.at().level();
            BlockPos op = o.at().pos();
            if (ol.isRainingAt(op)) ol.removeBlock(op, false);
            else ol.setBlockAndUpdate(op, net.minecraft.world.level.block.BaseFireBlock.getState(ol, op));
        }
    }

    /**
     * A coarser fire next to a split cell (Appendix B): the cell burns with the
     * volume-weighted mean of its children's burn odds; on success the
     * flammable fine blocks on the face towards the fire burn into fine fire.
     */
    private static void intoSplit(ServerLevel level, BlockPos pos, net.minecraft.core.Direction face, int chance, RandomSource random) {
        LatticeWorld w = LatticeWorld.of(level);
        Cell c = level instanceof LatticeLevel l
                ? new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()))
                : new Cell(0, pos.getX(), pos.getY(), pos.getZ());
        java.util.List<Cell> leaves = new java.util.ArrayList<>();
        java.util.List<BlockState> states = new java.util.ArrayList<>();
        leaves(w, c, leaves, states, 0);
        double odds = 0.0D;
        for (int i = 0; i < leaves.size(); i++) odds += burnOdds(states.get(i)) * Math.scalb(1.0D, 3 * (leaves.get(i).k() - c.k()));
        if (odds <= 0.0D || random.nextDouble() * chance >= odds) return;
        for (int i = 0; i < leaves.size(); i++) {
            Cell leaf = leaves.get(i);
            if (burnOdds(states.get(i)) <= 0 || !onFace(c, leaf, face)) continue;
            LatticeWorld.At at = w.at(leaf);
            if (at == null) continue;
            if (at.level().isRainingAt(at.pos())) at.level().removeBlock(at.pos(), false);
            else at.level().setBlockAndUpdate(at.pos(), net.minecraft.world.level.block.BaseFireBlock.getState(at.level(), at.pos()));
        }
    }

    private static int burnOdds(BlockState state) {
        return ((gulliverblocks.mixin.FireBlockAccessor) net.minecraft.world.level.block.Blocks.FIRE).gb$burnOdds(state);
    }

    private static boolean onFace(Cell top, Cell c, net.minecraft.core.Direction face) {
        int shift = top.k() - c.k(), max = (1 << shift) - 1;
        int lx = c.x() - (top.x() << shift), ly = c.y() - (top.y() << shift), lz = c.z() - (top.z() << shift);
        return switch (face) {
            case WEST -> lx == 0;
            case EAST -> lx == max;
            case DOWN -> ly == 0;
            case UP -> ly == max;
            case NORTH -> lz == 0;
            case SOUTH -> lz == max;
        };
    }

    private static void leaves(LatticeWorld w, Cell c, java.util.List<Cell> cells, java.util.List<BlockState> states, int depth) {
        if (depth > 8 || c.k() - 1 < w.minLattice()) return;
        for (int i = 0; i < 8; i++) {
            Cell ch = c.child(i);
            LatticeWorld.At at = w.at(ch);
            if (at == null || at.state().isAir()) continue;
            if (at.state().getBlock() == GBBlocks.SPLIT) leaves(w, ch, cells, states, depth + 1);
            else {
                cells.add(ch);
                states.add(at.state());
            }
        }
    }

    // ------------------------------------------------------------------ lava ignition (round 3, D154)

    /** Lava's own dice across scales, so vanilla's random sequence stays what it is. */
    public static final RandomSource LAVA_RANDOM = RandomSource.create();

    private static @Nullable BlockState seen(ServerLevel level, BlockPos pos) {
        if (level instanceof LatticeLevel l) return l.viewState(pos);
        return level.isLoaded(pos) ? level.getBlockState(pos) : null;
    }

    private static Cell cell(ServerLevel level, BlockPos pos) {
        return level instanceof LatticeLevel l
                ? new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()))
                : new Cell(0, pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * {@code LavaFluid.randomTick} at the seams, with vanilla's sampling: fine
     * lava lights fine fire beside or on the slice of a coarser block that
     * lava ignites (the fire then takes the owner by the fire row, chance x a);
     * coarser lava lights its own fire at a split cell with the chance of the
     * ignitable share of the cell's volume. Same-lattice ignition is vanilla's.
     */
    public static void lavaTick(ServerLevel level, BlockPos pos, RandomSource random) {
        int passes = random.nextInt(3);
        if (passes > 0) {
            BlockPos test = pos;
            for (int i = 0; i < passes; i++) {
                test = test.offset(random.nextInt(3) - 1, 1, random.nextInt(3) - 1);
                BlockState st = seen(level, test);
                if (st == null) return;
                if (st.isAir()) {
                    boolean lights = false;
                    for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) lights |= lavaIgnites(level, test.relative(d), random);
                    if (lights) {
                        level.setBlockAndUpdate(test, net.minecraft.world.level.block.BaseFireBlock.getState(level, test));
                        return;
                    }
                //#if MC >= 26.3
                } else if (st.is(net.minecraft.tags.BlockTags.BLOCKS_LAVA_FIRE_SPREAD)) {
                //#else
                //$$ } else if (st.blocksMotion()) {
                //#endif
                    return;
                }
            }
        } else {
            for (int i = 0; i < 3; i++) {
                BlockPos test = pos.offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
                BlockState above = seen(level, test.above());
                if (above == null) return;
                if (above.isAir() && lavaIgnites(level, test, random)) {
                    level.setBlockAndUpdate(test.above(), net.minecraft.world.level.block.BaseFireBlock.getState(level, test.above()));
                }
            }
        }
    }

    /** Whether lava lights fire at a marker: the slice of a coarser block lava ignites, or a split cell by its ignitable share. */
    private static boolean lavaIgnites(ServerLevel level, BlockPos pos, RandomSource random) {
        BlockState st = seen(level, pos);
        if (st == null) return false;
        if (st.getBlock() == GBBlocks.COVER) {
            Owner o = owner(level, pos, st);
            return o != null && o.at().state().ignitedByLava();
        }
        if (st.getBlock() != GBBlocks.SPLIT || (level instanceof LatticeLevel l && l.lattice() > 0)) return false;
        Cell c = cell(level, pos);
        java.util.List<Cell> leaves = new java.util.ArrayList<>();
        java.util.List<BlockState> states = new java.util.ArrayList<>();
        leaves(LatticeWorld.of(level), c, leaves, states, 0);
        double share = 0.0D;
        for (int i = 0; i < leaves.size(); i++) if (states.get(i).ignitedByLava()) share += Math.scalb(1.0D, 3 * (leaves.get(i).k() - c.k()));
        return share > 0.0D && random.nextDouble() < share;
    }

    /**
     * {@code FireBlock.isValidFireLocation} across scales: a fire also holds
     * beside the slice of a coarser block that burns and beside a split cell
     * with burnable content, so it lives long enough for the fire rows of
     * Appendix B to take them.
     */
    public static boolean fireHolds(net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        if (!(getter instanceof ServerLevel level) || (level instanceof LatticeLevel l && l.lattice() > 0)) return false;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            BlockPos n = pos.relative(d);
            BlockState st = seen(level, n);
            if (st == null) continue;
            if (st.getBlock() == GBBlocks.COVER) {
                Owner o = owner(level, n, st);
                if (o != null && burnOdds(o.at().state()) > 0) return true;
            } else if (st.getBlock() == GBBlocks.SPLIT) {
                java.util.List<Cell> leaves = new java.util.ArrayList<>();
                java.util.List<BlockState> states = new java.util.ArrayList<>();
                leaves(LatticeWorld.of(level), cell(level, n), leaves, states, 0);
                for (BlockState leaf : states) if (burnOdds(leaf) > 0) return true;
            }
        }
        return false;
    }

    //#if MC >= 26.3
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
    //#else
    //$$ public static boolean bonemealTarget(LevelReader level, BlockPos pos, BlockState marker) {
    //$$     Owner o = owner(level, pos, marker);
    //$$     return o != null && o.at().state().getBlock() instanceof BonemealableBlock b && b.isValidBonemealTarget(o.at().level(), o.at().pos(), o.at().state());
    //$$ }
    //$$
    //$$ public static boolean bonemealSuccess(LevelReader level, RandomSource random, BlockPos pos, BlockState marker) {
    //$$     Owner o = owner(level, pos, marker);
    //$$     if (o == null || !(o.at().state().getBlock() instanceof BonemealableBlock b)) return false;
    //$$     return random.nextDouble() < Math.scalb(1.0D, -3 * o.gap()) && b.isBonemealSuccess(o.at().level(), random, o.at().pos(), o.at().state());
    //$$ }
    //$$
    //$$ public static void bonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState marker) {
    //$$     Owner o = owner(level, pos, marker);
    //$$     if (o != null && o.at().state().getBlock() instanceof BonemealableBlock b && o.at().level() instanceof ServerLevel ol) {
    //$$         b.performBonemeal(ol, random, o.at().pos(), o.at().state());
    //$$     }
    //$$ }
    //#endif
}
