package gulliverblocks.matter;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.frame.Surfaces;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.mixin.BlockAttachedEntityAccessorR6E;
import gulliverblocks.mixin.EntityFrameAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Hanging things of a lattice (item frames, glow frames, paintings, leash knots; D342) stay attached to their lattice
 * block. Their block position is a position of their home lattice (absolute lattice coordinates, the same in every
 * tile), so vanilla's box from it (a 12/16 frame, a 2x2 painting) is a box in lattice blocks: it is mapped to the
 * world by 2^k. Their survival check (every 100 ticks) runs in their lattice level with that level's block position,
 * where the wall behind them is: before, they were re-anchored to the world block around them on export and popped
 * off within 100 ticks.
 *
 * On the client the home lattice comes with the entity (D343); position packets don't move a scaled hanging thing
 * there (it doesn't move; the add packet carries its lattice block position, the box is computed from it).
 */
public final class Hanging {
    private Hanging() {}

    /** The hanging thing whose survival is being checked in its lattice level right now (its box stays in level units). */
    private static @Nullable Entity inLattice;

    /** Whether a scaled hanging thing's box is being computed in lattice units right now (no mapping to the world). */
    public static boolean inLattice(Entity e) {
        return inLattice == e;
    }

    /**
     * After vanilla computed the box from the lattice block position (in lattice units): position and box in world
     * units, x 2^k (HangingEntity and LeashFenceKnotEntity {@code recalculateBoundingBox}).
     */
    public static void toWorld(Entity e) {
        int k = EntityItems.home(e);
        if (k == 0 || inLattice == e) return;
        double s = Math.scalb(1.0D, k);
        Vec3 p = e.position();
        AABB b = e.getBoundingBox();
        e.setPosRaw(p.x * s, p.y * s, p.z * s);
        e.setBoundingBox(new AABB(b.minX * s, b.minY * s, b.minZ * s, b.maxX * s, b.maxY * s, b.maxZ * s));
    }

    /** The lattice block position of a world point of a hanging thing of lattice k. */
    public static BlockPos latticePos(int k, double x, double y, double z) {
        double inv = Math.scalb(1.0D, -k);
        return BlockPos.containing(x * inv, y * inv, z * inv);
    }

    /**
     * A hanging thing made in a lattice level was just exported (Exporter): its block position becomes the absolute
     * lattice position of the block it was made at, and its box is computed again from it.
     */
    public static void exported(BlockAttachedEntity e, LatticeLevel from, BlockPos levelPos) {
        BlockPos abs = new BlockPos(from.toAbsX(levelPos.getX()), from.geometry().toAbsY(levelPos.getY()), from.toAbsZ(levelPos.getZ()));
        BlockAttachedEntityAccessorR6E a = (BlockAttachedEntityAccessorR6E) e;
        a.gb$r6eSetAttachedPos(abs);
        a.gb$r6eRecalculateBox();
    }

    /**
     * Vanilla's survival check of a scaled hanging thing in the world (BlockAttachedEntity.tick), run in its lattice
     * level: level, block position and box are that level's for the call, the world's again after it. The entity
     * section isn't told (the callback is muted), so nothing moves in the world. A lattice level that doesn't exist
     * (any more) keeps the thing where it is.
     */
    public static boolean survives(BlockAttachedEntity e) {
        int k = EntityItems.home(e);
        if (k == 0 || !(e.level() instanceof ServerLevel world) || world instanceof LatticeLevel || inLattice != null) return e.survives();
        BlockPos abs = e.getPos();
        LatticeLevel l = LatticeWorld.of(world).tileAt(k, abs.getX(), abs.getY(), abs.getZ());
        if (l == null) return true;
        BlockPos levelPos = l.levelPos(abs.getX(), abs.getY(), abs.getZ());
        EntityFrameAccessor f = (EntityFrameAccessor) e;
        BlockAttachedEntityAccessorR6E a = (BlockAttachedEntityAccessorR6E) e;
        Level was = e.level();
        Vec3 wPos = e.position();
        AABB wBox = e.getBoundingBox();
        EntityInLevelCallback callback = f.gb$levelCallback();
        f.gb$setLevelCallback(EntityInLevelCallback.NULL);
        f.gb$setLevel(l);
        inLattice = e;
        try {
            a.gb$r6eSetAttachedPos(levelPos);
            a.gb$r6eRecalculateBox();
            return e.survives();
        } finally {
            a.gb$r6eSetAttachedPos(abs);
            f.gb$setLevel(was);
            e.setPosRaw(wPos.x, wPos.y, wPos.z);
            f.gb$setLevelCallback(callback);
            e.setBoundingBox(wBox);
            inLattice = null;
        }
    }

    // ------------------------------------------------------------------ support by scaled walls

    private static final ThreadLocal<Boolean> MARKERS_SUPPORT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /**
     * Whether a scaled wall holds a painting (D342), computed before vanilla's support check: every block of the support
     * box, read through the level (a lattice level's covers, the world's markers), is solid, a diode, sturdy in the
     * middle of its face, or a marker standing for a solid block, and at least one is a marker. Vanilla's own scan reads
     * chunk sections, where covers are air; it still decides for walls without markers.
     */
    public static void markersSupport(Level level, AABB box, net.minecraft.world.entity.decoration.HangingEntity e) {
        boolean ok = true;
        boolean any = false;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            BlockState st = level.getBlockState(p);
            if (LatticeMarkerBlock.is(st)) {
                any = true;
                BlockState real = Surfaces.surface(level, p, st);
                if (real != st && real.isSolid()) continue;
            } else if (st.isSolid() || net.minecraft.world.level.block.DiodeBlock.isDiode(st)) {
                continue;
            }
            if (net.minecraft.world.level.block.Block.canSupportCenter(level, p, e.getDirection())) continue;
            ok = false;
            break;
        }
        MARKERS_SUPPORT.set(any && ok);
    }

    /** The answer of {@link #markersSupport} for the support check running now. */
    public static boolean markersSupported() {
        return MARKERS_SUPPORT.get();
    }

    /** The same for one marker at a known position (an item frame's wall). */
    public static boolean solid(Level level, BlockPos pos, BlockState state) {
        if (state.isSolid() || !LatticeMarkerBlock.is(state)) return state.isSolid();
        BlockState real = Surfaces.surface(level, pos, state);
        return real != state && real.isSolid();
    }
}
