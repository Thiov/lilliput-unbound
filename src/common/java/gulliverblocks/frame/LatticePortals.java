package gulliverblocks.frame;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BlockUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
//#if MC >= 1.21.2
import net.minecraft.world.entity.Relative;
//#else
//$$
//#endif
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Lattice portals (DESIGN.md 8.6; P3 rest, D143). A nether portal built
 * in lattice k is a lattice-k portal: a body in frame k that stands in it
 * goes to the other dimension's matching position, and the portal it
 * arrives in is searched for, and made when there is none, in that
 * dimension's lattice k. Everything is vanilla's rule in the lattice's own
 * units: the search radius (16 or 128 lattice blocks around the matching
 * point), the new portal (a 4 x 5 frame of lattice blocks), where in the
 * portal the body comes out.
 *
 * The portal step itself runs in the world (D114); this class is asked for
 * the destination there. It answers null whenever the portal is not a
 * lattice portal or no lattice portal can be made on the other side; the
 * body then travels by a normal portal as before.
 */
public final class LatticePortals {
    private LatticePortals() {}

    /** The level a new portal is in, and its inside (min corner, width, height). */
    public record Site(LatticeLevel level, BlockUtil.FoundRectangle portal) {}

    public static @Nullable TeleportTransition destination(ServerLevel world, Entity entity, BlockPos worldEntry) {
        if (world instanceof LatticeLevel) return null;
        LatticeLevel from = ScaleFrame.portalLevel(entity);
        BlockPos pos = ScaleFrame.portalPos(entity);
        if (from == null || pos == null || from.parent() != world) return null;
        BlockState portal = from.getBlockState(pos);
        if (!portal.is(Blocks.NETHER_PORTAL)) return null;
        // the block recorded in the frame is the one this portal step is about
        if (!BlockPos.containing(ScaleFrame.toWorld(from, Vec3.atCenterOf(pos))).equals(worldEntry)) return null;

        int k = from.lattice();
        ResourceKey<Level> dimension = world.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER;
        ServerLevel target = world.getServer().getLevel(dimension);
        if (target == null) return null;
        LatticeWorld tw = LatticeWorld.of(target);
        if (k < tw.minLattice() || k > tw.maxLattice()) return null;
        boolean toNether = dimension == Level.NETHER;

        // the matching point, in the target world and then in its lattice k
        double scale = DimensionType.getTeleportationScale(world.dimensionType(), target.dimensionType());
        WorldBorder border = target.getWorldBorder();
        //#if MC >= 1.21.2
        Vec3 match = border.clampVec3ToBound(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
        //#else
        //$$ Vec3 match = new Vec3(Mth.clamp(entity.getX() * scale, border.getMinX(), border.getMaxX() - 1.0E-5D), entity.getY(),
        //$$         Mth.clamp(entity.getZ() * scale, border.getMinZ(), border.getMaxZ() - 1.0E-5D));
        //#endif
        double inv = Math.scalb(1.0D, -k);
        int minCell = Mth.floor(target.getMinY() * inv) + 1;
        int maxCell = Mth.floor((placeableTop(target) + 1) * inv) - 6;
        if (maxCell < minCell) return null;
        int ax = Mth.floor(match.x * inv), ay = Mth.clamp(Mth.floor(match.y * inv), minCell, maxCell), az = Mth.floor(match.z * inv);
        LatticeLevel to = tw.levelOrCreate(k, ax, ay, az);
        if (to == null) return null;
        BlockPos approx = to.levelPos(ax, ay, az);

        BlockUtil.FoundRectangle exit;
        Optional<BlockPos> found = to.getPortalForcer().findClosestPortalPosition(approx, toNether, to.getWorldBorder());
        if (found.isPresent()) {
            exit = inside(to, found.get());
        } else {
            if (entity.isSpectator()) return null;
            Site made = create(target, tw, to, approx, portal.getValue(NetherPortalBlock.AXIS));
            if (made == null) return null;
            to = made.level();
            exit = made.portal();
        }

        if (gulliverblocks.debug.SelfTest.ENABLED)
            gulliverblocks.GulliverBlocks.LOGGER.info("lattice portal {} {} -> {}: body at {}, search around {} in {}, {} portal at {}", k,
                    world.dimension().identifier(), dimension.identifier(), entity.position(), approx, to.dimension().identifier(),
                    found.isPresent() ? "found" : "made", exit.minCorner);
        // where in the portal the body comes out: vanilla's rule, on the body in frame units
        Direction.Axis fromAxis = portal.getValue(NetherPortalBlock.AXIS);
        EntityDimensions dims = ScaleFrame.scale(entity.getDimensions(entity.getPose()), (float) inv);
        ScaleFrame.State st = ScaleFrame.state(entity);
        Vec3 fPos = st != null && st.frameLevel() == from && st.lattice() == k ? st.framePosition() : ScaleFrame.toFrame(from, entity.position());
        Vec3 offset = PortalShape.getRelativePosition(inside(from, pos), fromAxis, fPos, dims);
        BlockPos corner = exit.minCorner;
        Direction.Axis toAxis = to.getBlockState(corner).getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS).orElse(Direction.Axis.X);
        double right = dims.width() / 2.0D + (exit.axis1Size - dims.width()) * offset.x();
        double up = (exit.axis2Size - dims.height()) * offset.y();
        double forward = 0.5D + offset.z();
        boolean alongX = toAxis == Direction.Axis.X;
        Vec3 out = new Vec3(corner.getX() + (alongX ? right : forward), corner.getY() + up, corner.getZ() + (alongX ? forward : right));
        out = PortalShape.findCollisionFreePosition(out, to, entity, dims);
        //#if MC >= 1.21.2
        return new TeleportTransition(target, ScaleFrame.toWorld(to, out), Vec3.ZERO, fromAxis == toAxis ? 0.0F : 90.0F, 0.0F,
                Relative.union(Relative.DELTA, Relative.ROTATION), TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET));
        //#else
        //$$ // before 1.21.2 a transition has no relative parts: the body's own motion and view, turned with the portal (vanilla's)
        //$$ int turn = fromAxis == toAxis ? 0 : 90;
        //$$ Vec3 v = entity.getDeltaMovement();
        //$$ return new TeleportTransition(target, ScaleFrame.toWorld(to, out), turn == 0 ? v : new Vec3(v.z, v.y, -v.x), entity.getYRot() + turn,
        //$$         entity.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET));
        //#endif
    }

    /** The highest world y a portal may reach in this dimension (vanilla: below the Nether's roof). */
    private static int placeableTop(ServerLevel world) {
        return Math.min(world.getMaxY(), world.getMinY() + world.dimensionType().logicalHeight() - 1);
    }

    /** The portal blocks around one of them: min corner, width along the portal's axis, height. */
    private static BlockUtil.FoundRectangle inside(LatticeLevel l, BlockPos pos) {
        BlockState st = l.getBlockState(pos);
        return BlockUtil.getLargestRectangleAround(pos, st.getValue(BlockStateProperties.HORIZONTAL_AXIS), 21, Direction.Axis.Y, 21,
                p -> l.getBlockState(p) == st);
    }

    // ------------------------------------------------------------------ a new portal

    /**
     * Builds a portal of lattice k near {@code origin} (a position in
     * {@code l}): vanilla's 4 x 5 obsidian frame with a 2 x 3 inside, of
     * lattice blocks, standing in free space on solid ground. The lattice
     * can't dig into coarser blocks, so unlike vanilla the whole frame is
     * built in air (the bottom row rests on the ground), and the search
     * reads the lattice's view: world blocks are ground, world air is free.
     * Sites are looked for 16 lattice blocks around the origin, as vanilla
     * does; a fine lattice whose origin is deep inside world blocks then
     * looks for the nearest floor in the world's columns around it; last, a
     * platform in mid-air. Null when nothing fits.
     */
    public static @Nullable Site create(ServerLevel world, LatticeWorld w, LatticeLevel l, BlockPos origin, Direction.Axis axis) {
        int k = l.lattice();
        Direction dir = Direction.get(Direction.AxisDirection.POSITIVE, axis);
        BlockPos at = site(l, origin, dir, topCell(world, l));
        if (at == null && k < 0) {
            BlockPos floor = worldFloor(world, l, origin);
            if (floor != null) {
                int ax = Mth.floor(Math.scalb(floor.getX() + 0.5D, -k)), ay = floor.getY() << -k, az = Mth.floor(Math.scalb(floor.getZ() + 0.5D, -k));
                LatticeLevel there = w.levelOrCreate(k, ax, ay, az);
                if (there != null) {
                    BlockPos again = site(there, there.levelPos(ax, ay, az), dir, topCell(world, there));
                    if (again != null) {
                        l = there;
                        at = again;
                    }
                }
            }
        }
        boolean platform = false;
        if (at == null) {
            // a platform in mid-air, where the whole box is free
            at = origin.relative(dir, -1);
            for (int width = -1; width < 3; width++)
                for (int height = -1; height < 5; height++)
                    for (int side = -1; side < 2; side++)
                        if (!free(l, offset(at, dir, width, height, side))) return null;
            platform = true;
        }

        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        boolean ok = true;
        if (platform) {
            for (int width = -1; width < 3; width++)
                for (int side = -1; side < 2; side++) ok &= put(w, l, offset(at, dir, width, -1, side), obsidian);
        }
        for (int width = -1; width < 3; width++)
            for (int height = 0; height < 5; height++)
                if (width == -1 || width == 2 || height == 0 || height == 4) ok &= put(w, l, offset(at, dir, width, height, 0), obsidian);
        BlockState portal = Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS, axis);
        for (int width = 0; width < 2; width++)
            for (int height = 1; height < 4; height++) ok &= put(w, l, offset(at, dir, width, height, 0), portal);
        BlockPos corner = at.above();
        if (!ok || !l.getBlockState(corner).is(Blocks.NETHER_PORTAL)) return null;
        return new Site(l, new BlockUtil.FoundRectangle(corner, 2, 3));
    }

    /** The highest level y of {@code l} a portal's top row may be at. */
    private static int topCell(ServerLevel world, LatticeLevel l) {
        int top = Mth.floor(Math.scalb((double) (placeableTop(world) + 1), -l.lattice())) - 1;
        return Math.min(l.getMaxY(), l.geometry().toLevelY(top));
    }

    /**
     * The nearest place within 16 lattice blocks of the origin where the
     * frame stands on solid ground with free space for it; places with free
     * space on both sides first (vanilla's order). Null when there is none.
     */
    private static @Nullable BlockPos site(LatticeLevel l, BlockPos origin, Direction dir, int top) {
        int minY = Math.max(l.getMinY() + 1, origin.getY() - 16), maxY = Math.min(top - 4, origin.getY() + 16);
        double best = -1.0D, bestPartial = -1.0D;
        BlockPos full = null, partial = null;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (BlockPos.MutableBlockPos column : BlockPos.spiralAround(origin, 16, Direction.EAST, Direction.SOUTH)) {
            for (int y = maxY; y >= minY; y--) {
                m.set(column.getX(), y, column.getZ());
                if (!free(l, m) || !solid(l, m.move(Direction.DOWN))) continue;
                m.move(Direction.UP);
                if (!hosts(l, m, dir, 0)) continue;
                double d = origin.distSqr(m);
                if (hosts(l, m, dir, -1) && hosts(l, m, dir, 1)) {
                    if (best < 0.0D || d < best) {
                        best = d;
                        full = m.immutable();
                    }
                } else if (bestPartial < 0.0D || d < bestPartial) {
                    bestPartial = d;
                    partial = m.immutable();
                }
            }
        }
        return full != null ? full : partial;
    }

    /** Whether the frame can stand with its bottom-left inside corner's column at {@code at}, shifted sideways by {@code side}. */
    private static boolean hosts(LatticeLevel l, BlockPos at, Direction dir, int side) {
        for (int width = -1; width < 3; width++) {
            if (!solid(l, offset(at, dir, width, -1, side))) return false;
            for (int height = 0; height < 5; height++) if (!free(l, offset(at, dir, width, height, side))) return false;
        }
        return true;
    }

    private static BlockPos offset(BlockPos at, Direction dir, int width, int height, int side) {
        Direction across = dir.getClockWise();
        return at.offset(dir.getStepX() * width + across.getStepX() * side, height, dir.getStepZ() * width + across.getStepZ() * side);
    }

    private static boolean free(LatticeLevel l, BlockPos pos) {
        if (pos.getY() <= l.getMinY() || pos.getY() >= l.getMaxY()) return false;
        BlockState st = l.viewState(pos);
        return !LatticeMarkerBlock.is(st) && st.canBeReplaced() && st.getFluidState().isEmpty();
    }

    /** Ground: a solid block of the lattice, or coarser or finer content that fills the cell's collision. */
    private static boolean solid(LatticeLevel l, BlockPos pos) {
        BlockState st = l.viewState(pos);
        if (LatticeMarkerBlock.is(st)) return st.getFluidState().isEmpty() && !st.getCollisionShape(l, pos).isEmpty();
        return st.isSolid();
    }

    /**
     * For a fine lattice: the world block nearest to the origin's height,
     * in the world columns within 3 blocks of it, that is air above a solid
     * block (the top of a floor, where a fine portal can stand).
     */
    private static @Nullable BlockPos worldFloor(ServerLevel world, LatticeLevel l, BlockPos origin) {
        Vec3 w = ScaleFrame.toWorld(l, Vec3.atCenterOf(origin));
        BlockPos center = BlockPos.containing(w);
        int top = placeableTop(world) - 1, bottom = world.getMinY() + 1;
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (BlockPos.MutableBlockPos column : BlockPos.spiralAround(center, 3, Direction.EAST, Direction.SOUTH)) {
            double side = column.distSqr(center);
            for (int y = top; y >= bottom; y--) {
                m.set(column.getX(), y, column.getZ());
                if (!world.getBlockState(m).isAir()) continue;
                BlockState below = world.getBlockState(m.move(Direction.DOWN));
                if (LatticeMarkerBlock.is(below) || !below.isSolid()) continue;
                double score = Math.abs(y - center.getY()) + side * 0.01D;
                if (score < bestScore) {
                    bestScore = score;
                    best = new BlockPos(column.getX(), y, column.getZ());
                }
            }
        }
        return best;
    }

    private static boolean put(LatticeWorld w, LatticeLevel l, BlockPos pos, BlockState state) {
        return w.place(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()), state, false) == null;
    }
}
