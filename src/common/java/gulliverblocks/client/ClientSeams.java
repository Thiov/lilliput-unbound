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
        int top = Math.max(0, ClientLattices.maxLattice());
        for (int j = cell.k() + 1; j <= top; j++) {
            Cell o = cell.ancestor(j);
            LatticeTargeting.Where w = LatticeTargeting.where(o);
            if (w == null) continue;
            BlockState owner = w.state();
            if (owner.isAir()) continue;
            if (owner.getBlock() instanceof LatticeMarkerBlock m) {
                if (m.isSplit()) return Shapes.empty();
                continue;
            }
            int gap = j - cell.k();
            int sx = cell.x() - (o.x() << gap), sy = cell.y() - (o.y() << gap), sz = cell.z() - (o.z() << gap);
            return Seams.slice(owner, kind, ctx, gap, sx, sy, sz, () -> kind.of(owner, w.level(), w.pos(), ctx));
        }
        return Shapes.empty();
    }
}
