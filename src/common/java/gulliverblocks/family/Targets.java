package gulliverblocks.family;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Blocks the world aims at (R7, D369's smaller items): lodestones and lightning rods of a lattice. A compass linked
 * to a lattice lodestone stores the world dimension and the world block at the lodestone's centre (a lattice level's
 * dimension and positions mean nothing to the player's client), and the compass keeps its target while the world cell
 * there still holds a lodestone of some lattice. Thunder looks for lightning rods in the lattice levels too, each
 * within vanilla's 128 blocks of its own lattice (D351's rule: ranges in the block's own lattice blocks, so a 1/8 rod
 * draws lightning from 16 world blocks around), and a bolt striking a world cell that holds a lattice rod strikes it.
 */
public final class Targets {
    private Targets() {}

    /** {@code CompassItem.useOn}: the target of a lodestone at {@code pos} of {@code level}, in world terms. */
    public static GlobalPos lodestone(Level level, ResourceKey<Level> dimension, BlockPos pos) {
        if (!(level instanceof LatticeLevel l)) return GlobalPos.of(dimension, pos);
        Vec3 c = ScaleFrame.toWorld(l, Vec3.atCenterOf(pos));
        return GlobalPos.of(l.parent().dimension(), BlockPos.containing(c));
    }

    /** {@code LodestoneTracker.tick}: whether the world cell at {@code pos} holds a lodestone of some lattice. */
    public static boolean scaledLodestone(ServerLevel world, BlockPos pos) {
        if (world instanceof LatticeLevel) return false;
        if (!world.isLoaded(pos)) return true; // compasses tick every tick: never load a chunk for this (kept until it is loaded)
        if (!LatticeMarkerBlock.is(world.getBlockState(pos))) return false;
        return find(LatticeWorld.of(world), new Cell(0, pos.getX(), pos.getY(), pos.getZ()), s -> s.is(Blocks.LODESTONE)) != null;
    }

    /** The topmost real block of a marker cell's content (a cover's owner, a split cell's finer blocks) matching. */
    private static @Nullable Cell find(LatticeWorld w, Cell cell, Predicate<BlockState> what) {
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() == Kind.COVERED) return info.state() != null && what.test(info.state()) ? info.owner() : null;
        return search(w, cell, what, 0);
    }

    private static @Nullable Cell search(LatticeWorld w, Cell c, Predicate<BlockState> what, int depth) {
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        if (info.kind() == Kind.REAL) return info.state() != null && what.test(info.state()) ? c : null;
        if (info.kind() != Kind.SPLIT || c.k() - 1 < w.minLattice() || depth > 8) return null;
        Cell best = null;
        for (int i = 0; i < 8; i++) {
            Cell f = search(w, c.child(i), what, depth + 1);
            if (f != null && (best == null || (f.y() + 1.0D) * Math.scalb(1.0D, f.k()) > (best.y() + 1.0D) * Math.scalb(1.0D, best.k()))) best = f;
        }
        return best;
    }

    /**
     * {@code ServerLevel.findLightningRod}: the closest rod of the world ({@code vanilla}) or of a lattice level, each
     * found within 128 blocks of its own lattice and only where it is the topmost block (in its lattice and its world
     * cell in the world). A lattice rod's target is the world cell above the one holding its top: the bolt's strike
     * position is then that cell. Null when vanilla's answer stands.
     */
    public static @Nullable Optional<BlockPos> lightningRod(ServerLevel world, BlockPos center, Optional<BlockPos> vanilla) {
        if (world instanceof LatticeLevel) return null;
        LatticeWorld w = LatticeWorld.of(world);
        Vec3 c = Vec3.atBottomCenterOf(center);
        BlockPos best = null;
        double bestD = vanilla.map(p -> Vec3.atBottomCenterOf(p).distanceToSqr(c)).orElse(Double.MAX_VALUE);
        for (LatticeLevel l : levelsAround(w, c)) {
            Vec3 lc = ScaleFrame.toFrame(l, c);
            Optional<BlockPos> rod = l.getPoiManager().findClosest(p -> p.is(PoiTypes.LIGHTNING_ROD),
                    p -> p.getY() == l.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) - 1 && open(world, l, p),
                    BlockPos.containing(lc), 128, PoiManager.Occupancy.ANY);
            if (rod.isEmpty()) continue;
            Vec3 top = ScaleFrame.toWorld(l, new Vec3(rod.get().getX() + 0.5D, rod.get().getY() + 1.0D - 1.0E-4D, rod.get().getZ() + 0.5D));
            BlockPos target = BlockPos.containing(top).above();
            double d = Vec3.atBottomCenterOf(target).distanceToSqr(c);
            if (d < bestD) {
                bestD = d;
                best = target;
            }
        }
        return best == null ? null : Optional.of(best);
    }

    /** The lattice levels around a world point: each coarse lattice, each fine lattice's tile there (every page of a paged one, D387). */
    private static java.util.List<LatticeLevel> levelsAround(LatticeWorld w, Vec3 c) {
        java.util.List<LatticeLevel> out = new java.util.ArrayList<>();
        for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
            if (k == 0) continue;
            if (k > 0) {
                if (w.lattice(k) != null) out.add(w.lattice(k));
                continue;
            }
            double s = Math.scalb(1.0D, k);
            int ax = (int) Math.floor(c.x / s), az = (int) Math.floor(c.z / s);
            gulliverblocks.lattice.LatticePages pages = w.pages(k);
            if (pages == null) {
                LatticeLevel l = w.tileAt(k, ax, az);
                if (l != null) out.add(l);
            } else {
                for (int n = 0; n < pages.count(); n++) {
                    LatticeLevel l = w.tile(k, LatticeLevel.tileOf(ax), LatticeLevel.tileOf(az), n);
                    if (l != null) out.add(l);
                }
            }
        }
        return out;
    }

    /** The lattice rod a bolt striking this world cell strikes (the topmost one there), or null. */
    public static LatticeWorld.@Nullable At rodAt(Level level, BlockPos strike) {
        if (!(level instanceof ServerLevel world) || world instanceof LatticeLevel || !LatticeMarkerBlock.is(world.getBlockState(strike))) return null;
        LatticeWorld w = LatticeWorld.of(world);
        Cell rod = find(w, new Cell(0, strike.getX(), strike.getY(), strike.getZ()), st -> st.getBlock() instanceof LightningRodBlock);
        return rod == null ? null : w.at(rod);
    }

    /**
     * {@code LightningBolt.spawnFire} for a bolt striking a lattice rod (D387): vanilla's fire, at the rod's lattice: the
     * cell above the rod's top and {@code more} random cells around it, each where vanilla's fire may stand. True when
     * the bolt struck a lattice rod (vanilla's world fire is then not lit).
     */
    public static boolean fire(net.minecraft.world.entity.LightningBolt bolt, int more) {
        LatticeWorld.At rod = rodAt(bolt.level(), BlockPos.containing(bolt.getX(), bolt.getY() - 1.0E-6D, bolt.getZ()));
        if (rod == null) return false;
        ServerLevel l = rod.level();
        BlockPos at = rod.pos().above();
        if (!l.canSpreadFireAround(at)) return true;
        for (int i = 0; i <= more; i++) {
            BlockPos p = i == 0 ? at : at.offset(l.getRandom().nextInt(3) - 1, l.getRandom().nextInt(3) - 1, l.getRandom().nextInt(3) - 1);
            BlockState fire = net.minecraft.world.level.block.BaseFireBlock.getState(l, p);
            if (l.getBlockState(p).isAir() && fire.canSurvive(l, p)) l.setBlockAndUpdate(p, fire);
        }
        return true;
    }

    /** The world cell holding the rod's top is the topmost non-air cell of its world column. */
    private static boolean open(ServerLevel world, LatticeLevel l, BlockPos rod) {
        Vec3 top = ScaleFrame.toWorld(l, new Vec3(rod.getX() + 0.5D, rod.getY() + 1.0D - 1.0E-4D, rod.getZ() + 0.5D));
        BlockPos cell = BlockPos.containing(top);
        return cell.getY() >= world.getHeight(Heightmap.Types.WORLD_SURFACE, cell.getX(), cell.getZ()) - 1;
    }

    /** {@code LightningBolt.powerLightningRod}: a bolt striking a world cell that holds a lattice rod strikes the topmost one. */
    public static void strike(Level level, BlockPos strike) {
        LatticeWorld.At at = rodAt(level, strike);
        if (at == null) return;
        BlockState st = at.level().getBlockState(at.pos());
        if (st.getBlock() instanceof LightningRodBlock r) r.onLightningStrike(st, at.level(), at.pos());
    }
}
