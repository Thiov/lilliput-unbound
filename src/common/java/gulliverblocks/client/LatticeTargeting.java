package gulliverblocks.client;

import gulliverblocks.GBConfig;
import gulliverblocks.api.Bodies;
import gulliverblocks.hands.Aim;
import gulliverblocks.hands.Hands;
import gulliverblocks.hands.LatticeBlockHitResult;
import gulliverblocks.item.WandItem;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Client targeting and the outline of lattice blocks (DESIGN.md 9.1, 14.5).
 *
 * After vanilla's pick, the crosshair ray is cast against every client
 * lattice level in that level's coordinates; the nearest hit wins, ties go
 * to the finer lattice. A lattice hit replaces {@code Minecraft.hitResult}
 * with a {@link LatticeBlockHitResult}; hits on the world stay vanilla's.
 *
 * The outline is the hit block's own shape in its lattice, handed to
 * vanilla's outline drawing as a shape in world units ({@link Outlines}),
 * so it is vanilla's outline at size. When the action would take a whole
 * cell (sweeping), the outline is that cell.
 *
 * Nothing here was run in a client (owner rule); see docs/status/P4.md.
 */
public final class LatticeTargeting {
    /** The Lattice Wand's overlay switch: the outline shows the octant of the hit cell under the crosshair. */
    private static boolean corner;
    private static boolean failed;

    private LatticeTargeting() {}

    public static void init() {
        WandItem.gridSwitch = () -> corner = !corner;
    }

    public static boolean cornerShown() {
        return corner;
    }

    /** A cell's client level and its position there. */
    public record Where(ClientLevel level, BlockPos pos, @Nullable LatticeTransform transform) {
        public BlockState state() {
            return level.getBlockState(pos);
        }
    }

    /** Where a cell's block is on the client: the world for lattice 0, else the client lattice level holding it; null when not loaded. */
    public static @Nullable Where where(Cell c) {
        if (c.k() == 0) {
            ClientLevel world = Minecraft.getInstance().level;
            return world == null ? null : new Where(world, new BlockPos(c.x(), c.y(), c.z()), null);
        }
        // tile-local x = absolute - tile * 2^24 - 2^23 (D34), inside the tile for tile = floor(absolute / 2^24)
        ClientLatticeLevel l = c.k() > 0 ? ClientLattices.get(c.k(), 0, 0)
                : ClientLattices.get(c.k(), Math.floorDiv(c.x(), 1 << LatticeTransform.TILE_BITS), Math.floorDiv(c.z(), 1 << LatticeTransform.TILE_BITS));
        if (l == null) return null;
        LatticeTransform t = l.transform();
        long x = c.x() - (long) t.ax(), y = c.y() - (long) t.ay(), z = c.z() - (long) t.az();
        return new Where(l, new BlockPos((int) x, (int) y, (int) z), t);
    }

    // ------------------------------------------------------------------ the pick (9.1)

    /** Minecraft.pick, after vanilla: the nearest of vanilla's hit and the hits in every lattice level. */
    public static @Nullable HitResult refine(@Nullable HitResult vanilla, float partialTicks) {
        if (failed) return vanilla;
        try {
            return pick(vanilla, partialTicks);
        } catch (RuntimeException e) {
            failed = true;
            gulliverblocks.GulliverBlocks.LOGGER.error("Lattice targeting failed and is off for this session", e);
            return vanilla;
        }
    }

    private static @Nullable HitResult pick(@Nullable HitResult vanilla, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        LocalPlayer player = mc.player;
        if (camera == null || player == null || mc.level == null) return vanilla;
        java.util.List<ClientLatticeLevel> levels = ClientLattices.levels();
        if (levels.isEmpty()) return vanilla;
        Vec3 from = camera.getEyePosition(partialTicks);
        Vec3 dir = camera.getViewVector(partialTicks);
        double reach = player.blockInteractionRange();
        Vec3 to = from.add(dir.x * reach, dir.y * reach, dir.z * reach);
        double bestD = Double.POSITIVE_INFINITY;
        int bestK = 0;
        // A marker presents lattice content (D242): that content is picked in its own level below, so vanilla's
        // hit on the marker never wins (a cover would otherwise beat the big block it slices, ties going finer).
        boolean marker = vanilla instanceof BlockHitResult vb && vb.getType() == HitResult.Type.BLOCK
                && gulliverblocks.block.LatticeMarkerBlock.is(mc.level.getBlockState(vb.getBlockPos()));
        if (vanilla != null && vanilla.getType() != HitResult.Type.MISS && !marker) bestD = vanilla.getLocation().distanceToSqr(from);
        LatticeBlockHitResult best = null;
        for (ClientLatticeLevel l : levels) {
            LatticeTransform t = l.transform();
            Vec3 lf = new Vec3(t.toLevelX(from.x), t.toLevelY(from.y), t.toLevelZ(from.z));
            Vec3 lt = new Vec3(t.toLevelX(to.x), t.toLevelY(to.y), t.toLevelZ(to.z));
            BlockHitResult h = l.clip(new ClipContext(lf, lt, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (h.getType() == HitResult.Type.MISS) continue;
            BlockPos p = h.getBlockPos();
            // a seam band is the neighbouring tile's mirror: that tile reports the same block
            if (l.isBandChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
            // A marker of a lattice level presents the content of a finer level, like a marker of the world: that
            // content is picked in its own level (D291). The marker's shape is the union of that content, so both
            // hits are the same point, and which of the two was "nearer" came down to rounding in two levels'
            // coordinates: from up close the marker won, and a click or a held attack went to a cell with no block.
            if (gulliverblocks.block.LatticeMarkerBlock.is(l.getBlockState(p))) continue;
            Vec3 hl = h.getLocation();
            Vec3 world = new Vec3(t.toWorldX(hl.x), t.toWorldY(hl.y), t.toWorldZ(hl.z));
            double d = world.distanceToSqr(from);
            if (!Aim.beats(d, t.lattice(), bestD, bestK)) continue;
            bestD = d;
            bestK = t.lattice();
            best = new LatticeBlockHitResult(world, h.getDirection(), Outlines.cell(t, p.getX(), p.getY(), p.getZ()), h.isInside());
        }
        if (best != null) return best;
        return marker ? BlockHitResult.miss(to, net.minecraft.core.Direction.getApproximateNearest(dir.x, dir.y, dir.z), BlockPos.containing(to)) : vanilla;
    }

    /** The state vanilla's attack code should see at the position of the current hit: the lattice block's for a lattice hit. */
    public static BlockState attackState(ClientLevel level, BlockPos pos, @Nullable HitResult hit) {
        if (hit instanceof LatticeBlockHitResult h && h.getBlockPos().equals(pos)) {
            Where w = where(h.cell());
            return w == null ? Blocks.AIR.defaultBlockState() : w.state();
        }
        return level.getBlockState(pos);
    }

    // ------------------------------------------------------------------ what an action would take

    /**
     * The current hit as a lattice hit when the action on it is not
     * vanilla's: a block of a lattice level, or a block of the world that
     * this body would sweep. Null: vanilla.
     */
    public static @Nullable LatticeBlockHitResult actionTarget(@Nullable HitResult hit, BlockPos pos) {
        if (hit instanceof LatticeBlockHitResult h) return h.getBlockPos().equals(pos) ? h : null;
        if (!(hit instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK || !b.getBlockPos().equals(pos)) return null;
        LatticeBlockHitResult h = ofWorld(b);
        return mode(h) == Hands.Mode.WHOLE ? null : h;
    }

    /** A vanilla hit on a block of the world as a lattice hit (lattice 0). */
    public static LatticeBlockHitResult ofWorld(BlockHitResult b) {
        BlockPos p = b.getBlockPos();
        return new LatticeBlockHitResult(b.getLocation(), b.getDirection(), new Cell(0, p.getX(), p.getY(), p.getZ()), b.isInside());
    }

    /** What mining the hit takes for the local player (the server decides the same way from its own state). */
    public static Hands.Mode mode(LatticeBlockHitResult h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return Hands.Mode.WHOLE;
        return Aim.mode(bodyLattice(mc.player), h.lattice());
    }

    static int bodyLattice(LocalPlayer p) {
        return Bodies.latticeFor(Bodies.size(p));
    }

    /** The cell an action on the hit takes: the cell of a sweep, else the hit block. */
    public static Cell taken(LatticeBlockHitResult h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return h.cell();
        Vec3 l = h.getLocation();
        double n = Aim.nudge(h.lattice());
        double x = l.x - h.getDirection().getStepX() * n, y = l.y - h.getDirection().getStepY() * n, z = l.z - h.getDirection().getStepZ() * n;
        if (corner && holdsWand(mc.player)) {
            // where the wand puts the block (D283): your size, or one step smaller when it already is your size
            int to = gulliverblocks.hands.Wand.target(h.lattice(), bodyLattice(mc.player), false);
            if (to < h.lattice() && to >= GBConfig.INSTANCE.minLattice) return Aim.containing(to, x, y, z);
        }
        return mode(h) == Hands.Mode.SWEEP ? h.cell().ancestor(bodyLattice(mc.player)) : h.cell();
    }

    static boolean holdsWand(LocalPlayer p) {
        return p.getMainHandItem().getItem() instanceof WandItem || p.getOffhandItem().getItem() instanceof WandItem;
    }

    // ------------------------------------------------------------------ the outline (9.1, 14.5)

    /**
     * LevelExtractor.extractBlockOutline: sets the outline of a lattice hit
     * (or of the cell an action on a world block would take) and
     * returns true; false leaves the outline to vanilla.
     */
    public static boolean extractOutline(Camera camera, LevelRenderState out) {
        if (failed) return false;
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.hitResult;
        LatticeBlockHitResult h;
        if (hit instanceof LatticeBlockHitResult l) {
            h = l;
        } else if (hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK && mc.player != null && mc.level != null) {
            if (mc.level.getBlockState(b.getBlockPos()).isAir()) return false;
            h = ofWorld(b);
            if (taken(h).equals(h.cell())) return false;
        } else {
            return false;
        }
        out.blockOutlineRenderState = null;
        try {
            Where w = where(h.cell());
            if (w == null) return true;
            BlockState state = w.state();
            if (state.isAir()) return true;
            Cell taken = taken(h);
            double scale = Math.scalb(1.0D, h.lattice());
            Outlines.Placed placed;
            if (taken.equals(h.cell())) {
                VoxelShape shape = state.getShape(w.level(), w.pos(), CollisionContext.empty());
                placed = Outlines.place(shape, scale, h.cell().x() * scale, h.cell().y() * scale, h.cell().z() * scale);
            } else {
                placed = Outlines.cube(taken);
            }
            if (placed == null) return true;
            boolean translucent = mc.getModelManager().getBlockStateModelSet().get(state).hasMaterialFlag(1);
            out.blockOutlineRenderState = new BlockOutlineRenderState(placed.base(), translucent, mc.options.highContrastBlockOutline().get(),
                    placed.shape());
        } catch (RuntimeException e) {
            failed = true;
            gulliverblocks.GulliverBlocks.LOGGER.error("Lattice outline failed and is off for this session", e);
        }
        return true;
    }
}
