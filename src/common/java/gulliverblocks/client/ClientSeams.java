package gulliverblocks.client;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.seam.Seams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What split and cover markers present on the client (DESIGN.md 6.1, 6.2;
 * D242): the same shapes as on the server ({@link Seams}), read from the
 * client's world and client lattice levels instead of the octree. Without
 * them every marker had an empty collision, outline and support shape on
 * the client, so the client walked players into scaled content the server
 * collides with (the jitter of play-test 1).
 *
 * A split cell is the union of its children in the next finer client
 * level (child markers recurse through their own level). A cover is the
 * slice of its owner: the first real block on the way up through the
 * coarser levels (world cells, then coarse lattice levels, where an empty
 * cell is stored as air). A split marker on that way means the cover is
 * stale (nothing owns it from above): empty, like the server's octree.
 */
public final class ClientSeams implements Seams.ShapeSource {
    /** Split shapes by cell and kind; cleared whenever a client lattice level's blocks change. */
    private static final Map<Cell, VoxelShape[]> SPLITS = new ConcurrentHashMap<>();

    private ClientSeams() {}

    public static void init() {
        Seams.client = new ClientSeams();
        Seams.clientStates = cell -> {
            LatticeTargeting.Where w = LatticeTargeting.where(cell);
            return w == null ? null : w.state();
        };
    }

    /** Blocks of a client lattice level changed (or levels came or went): split shapes are stale. */
    public static void changed() {
        SPLITS.clear();
    }

    @Override
    public @Nullable VoxelShape shape(boolean split, BlockGetter level, BlockPos pos, CollisionContext ctx, Seams.Kind kind) {
        Cell c = cellOf(level, pos);
        if (c == null) return null;
        return split ? split(c, ctx, kind) : cover(c, ctx, kind);
    }

    /** The absolute cell of a block of the client's world or of a client lattice level; null for anything else. */
    static @Nullable Cell cellOf(BlockGetter level, BlockPos pos) {
        if (level instanceof ClientLatticeLevel l) return Outlines.cell(l.transform(), pos.getX(), pos.getY(), pos.getZ());
        if (level instanceof ClientLevel && level == Minecraft.getInstance().level) return new Cell(0, pos.getX(), pos.getY(), pos.getZ());
        return null;
    }

    private static VoxelShape split(Cell cell, CollisionContext ctx, Seams.Kind kind) {
        if (!ClientLattices.has(cell.k() - 1)) return Shapes.empty();
        boolean cacheable = Seams.cacheable(ctx, kind);
        if (cacheable) {
            VoxelShape[] v = SPLITS.get(cell);
            if (v != null && v[kind.ordinal()] != null) return v[kind.ordinal()];
        }
        VoxelShape out = Shapes.empty();
        for (int i = 0; i < 8; i++) {
            LatticeTargeting.Where w = LatticeTargeting.where(cell.child(i));
            if (w == null) continue;
            BlockState state = w.state();
            if (state.isAir()) continue;
            out = Seams.addChild(out, i, kind.of(state, w.level(), w.pos(), ctx));
        }
        out = out.optimize();
        if (cacheable) {
            if (SPLITS.size() > 65536) SPLITS.clear();
            SPLITS.computeIfAbsent(cell, c -> new VoxelShape[Seams.Kind.values().length])[kind.ordinal()] = out;
        }
        return out;
    }

    private static VoxelShape cover(Cell cell, CollisionContext ctx, Seams.Kind kind) {
        Owner o = owner(cell);
        if (o == null) return Shapes.empty();
        int gap = o.cell().k() - cell.k();
        int sx = cell.x() - (o.cell().x() << gap), sy = cell.y() - (o.cell().y() << gap), sz = cell.z() - (o.cell().z() << gap);
        BlockState state = o.where().state();
        return Seams.slice(state, kind, ctx, gap, sx, sy, sz, () -> kind.of(state, o.where().level(), o.where().pos(), ctx));
    }

    /** The real block whose volume holds a cell (its coarser owner) and where it is. */
    public record Owner(Cell cell, LatticeTargeting.Where where) {
    }

    /**
     * The first real block above a cell through the coarser client levels, or
     * null (nothing owns it from above, or a split marker on the way: the cell
     * is owned at its own lattice or finer).
     */
    public static @Nullable Owner owner(Cell cell) {
        int top = Math.max(0, ClientLattices.maxLattice());
        for (int j = cell.k() + 1; j <= top; j++) {
            Cell o = cell.ancestor(j);
            LatticeTargeting.Where w = LatticeTargeting.where(o);
            if (w == null) continue;
            BlockState state = w.state();
            if (state.isAir()) continue;
            if (state.getBlock() instanceof LatticeMarkerBlock m) {
                if (m.isSplit()) return null;
                continue;
            }
            return new Owner(o, w);
        }
        return null;
    }
}
