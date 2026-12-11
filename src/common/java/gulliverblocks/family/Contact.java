package gulliverblocks.family;

import gulliverblocks.api.Bodies;
import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.frame.FrameSpace;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import gulliverblocks.mixin.EntityFrameAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.WitherRoseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Contact effects across scales (R7, D368). A body touches markers where it meets blocks of another lattice: a split
 * cell stands for the finer blocks inside it, a cover for the coarser block it slices. Vanilla asks the marker, which
 * had no effect of its own, so a 1/8 cactus pricked no one and a normal cobweb never held a framed 1/8 body. The
 * marker now forwards {@code entityInside} (a split cell to the finer blocks the body's box touches, a cover to its
 * owner), and a body on the ground or landing forwards {@code stepOn} and {@code fallOn} from the marker cells under
 * its feet; each block acts at most once per body and tick, in its own level, by its own vanilla code.
 *
 * Which blocks act on which bodies is a size rule: harm (fire, soul fire, campfires, magma, wither roses) when the
 * block is at least an eighth of the body (a normal body burns on 1/8 fire, not on 1/16 fire); spines (cactus, sweet
 * berry bushes) when the body is less than 4 times the block, Gulliver's prick-proof size (#41: giants from 4x don't
 * feel a normal cactus, so a normal body doesn't feel a 1/4 or 1/8 one); hold (cobwebs, powder snow) when the block
 * is at least half the body (a 1/8 cobweb holds a 1/8 body, a normal body walks through it); farmland is trampled by
 * vanilla's own test (fall distance, body volume) measured in the farmland's blocks. Damage lands in the body's world
 * ({@code MixinHurtInWorldR6B}, frames: Appendix A). Blocks of the body's own level stay vanilla's (and Gulliver's).
 */
public final class Contact {
    private Contact() {}

    /** What a block does on contact, for the size rule. */
    public enum Effect { NONE, HARM, SPINES, HOLD, TRAMPLE }

    /** Gulliver's prick-proof size (#41): a body at least this many times a spiny block doesn't feel it. */
    public static final double PRICK_PROOF = 4.0D;

    public static Effect effect(Block b) {
        if (b instanceof CactusBlock || b instanceof SweetBerryBushBlock) return Effect.SPINES;
        if (b instanceof BaseFireBlock || b instanceof CampfireBlock || b instanceof MagmaBlock || b instanceof WitherRoseBlock) return Effect.HARM;
        if (b instanceof WebBlock || b instanceof PowderSnowBlock) return Effect.HOLD;
        if (b instanceof FarmlandBlock) return Effect.TRAMPLE;
        return Effect.NONE;
    }

    /** The size rule (D368) for a block of edge {@code block} and a body of size {@code body} (world blocks). */
    public static boolean acts(Effect e, double block, double body) {
        double eps = 1e-9D;
        return switch (e) {
            case HARM -> block * 8.0D >= body * (1.0D - eps);
            case SPINES -> body < block * PRICK_PROOF * (1.0D - eps);
            case HOLD -> block * 2.0D >= body * (1.0D - eps);
            case TRAMPLE -> true;
            case NONE -> false;
        };
    }

    /** A real block behind a marker: its level, position, state and lattice. */
    private record Hit(ServerLevel level, BlockPos pos, BlockState state, int k) {
    }

    private record Key(int body, Object level, long pos, int event) {
    }

    private static final Set<Key> SEEN = new HashSet<>();
    private static long seenTick = Long.MIN_VALUE;

    /** Each block acts once per body, event and tick (a body touches several markers of one big block). */
    private static boolean fresh(ServerLevel world, Entity e, Hit h, int event) {
        long t = world.getServer() == null ? world.getGameTime() : world.getServer().getTickCount();
        if (t != seenTick) {
            SEEN.clear();
            seenTick = t;
        }
        if (SEEN.size() > 65536) SEEN.clear();
        return SEEN.add(new Key(e.getId(), h.level(), h.pos().asLong(), event));
    }

    // ------------------------------------------------------------------ cells and boxes

    private static int latticeOf(Level level) {
        return level instanceof FrameSpace f ? f.lattice() : 0;
    }

    private static LatticeWorld worldOf(ServerLevel level) {
        return LatticeWorld.of(level instanceof LatticeLevel l ? l.parent() : level);
    }

    private static Cell cellOf(ServerLevel level, BlockPos pos) {
        if (level instanceof LatticeLevel l)
            return new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()));
        return new Cell(0, pos.getX(), pos.getY(), pos.getZ());
    }

    /** A box of the body's level (frame units when it is a lattice level) in world units. */
    private static AABB toWorld(Level level, AABB box) {
        if (!(level instanceof FrameSpace f)) return box;
        Vec3 a = ScaleFrame.toWorld(f, new Vec3(box.minX, box.minY, box.minZ));
        Vec3 b = ScaleFrame.toWorld(f, new Vec3(box.maxX, box.maxY, box.maxZ));
        return new AABB(a, b);
    }

    private static boolean touches(Cell c, AABB box) {
        double s = Math.scalb(1.0D, c.k());
        return box.intersects(c.x() * s, c.y() * s, c.z() * s, (c.x() + 1) * s, (c.y() + 1) * s, (c.z() + 1) * s);
    }

    /** The real blocks with a contact effect a marker cell stands for, within the world box. */
    private static List<Hit> behind(LatticeWorld w, Cell cell, AABB box) {
        List<Hit> out = new ArrayList<>(2);
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() == Kind.COVERED) {
            add(w, info.owner(), info.state(), out);
        } else if (info.kind() == Kind.SPLIT) {
            for (int i = 0; i < 8; i++) collect(w, cell.child(i), box, out, 0);
        }
        return out;
    }

    private static void collect(LatticeWorld w, Cell c, AABB box, List<Hit> out, int depth) {
        if (c.k() < w.minLattice() || !touches(c, box)) return;
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        if (info.kind() == Kind.REAL) {
            add(w, c, info.state(), out);
        } else if (info.kind() == Kind.SPLIT && depth < 8) {
            for (int i = 0; i < 8; i++) collect(w, c.child(i), box, out, depth + 1);
        }
    }

    private static void add(LatticeWorld w, Cell c, BlockState state, List<Hit> out) {
        if (state == null || state.isAir() || LatticeMarkerBlock.is(state) || effect(state.getBlock()) == Effect.NONE) return;
        LatticeWorld.At at = w.at(c);
        if (at == null) return;
        BlockState real = at.level().getBlockState(at.pos());
        if (real.getBlock() != state.getBlock()) return;
        out.add(new Hit(at.level(), at.pos(), real, c.k()));
    }

    // ------------------------------------------------------------------ the three contacts

    /** {@code LatticeMarkerBlock.entityInside}: the body's box is inside a marker cell. */
    public static void inside(Level level, BlockPos pos, Entity e, InsideBlockEffectApplier applier, boolean precise) {
        if (!(level instanceof ServerLevel sl) || !e.isAlive()) return;
        LatticeWorld w = worldOf(sl);
        if (w == null) return;
        AABB box = toWorld(level, e.getBoundingBox().deflate(1.0E-5F));
        double size = Bodies.size(e);
        for (Hit h : behind(w, cellOf(sl, pos), box)) {
            Effect eff = effect(h.state().getBlock());
            if (eff == Effect.TRAMPLE || h.state().getBlock() instanceof MagmaBlock) continue;
            if (!acts(eff, Math.scalb(1.0D, h.k()), size) || !fresh(sl, e, h, 0)) continue;
            if (h.state().getBlock() instanceof PowderSnowBlock && e instanceof LivingEntity) {
                // vanilla holds a living body only when its feet are in the snow (its "in block"): read at the snow's scale
                if (!touches(cellOf(h.level(), h.pos()), feet(level, e))) continue;
                EntityFrameAccessor a = (EntityFrameAccessor) e;
                a.gb$setInBlockState(h.state());
                try {
                    h.state().entityInside(h.level(), h.pos(), e, applier, precise);
                } finally {
                    a.gb$setInBlockState(null);
                }
                continue;
            }
            h.state().entityInside(h.level(), h.pos(), e, applier, precise);
        }
    }

    private static AABB feet(Level level, Entity e) {
        Vec3 p = e.position();
        return toWorld(level, new AABB(p.x, p.y, p.z, p.x, p.y, p.z).inflate(1.0E-6D));
    }

    /** The marker cells under a body's feet (its level's units) and the world box of its sole. */
    private static List<Hit> underFeet(ServerLevel level, Entity e, int event) {
        LatticeWorld w = worldOf(level);
        if (w == null) return List.of();
        AABB b = e.getBoundingBox();
        double eps = 1.0E-4D;
        int y = Mth.floor(b.minY - eps);
        AABB sole = toWorld(level, new AABB(b.minX + 1.0E-5D, b.minY - eps, b.minZ + 1.0E-5D, b.maxX - 1.0E-5D, b.minY, b.maxZ - 1.0E-5D));
        List<Hit> out = new ArrayList<>(2);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(b.minX + 1.0E-5D); x <= Mth.floor(b.maxX - 1.0E-5D); x++) {
            for (int z = Mth.floor(b.minZ + 1.0E-5D); z <= Mth.floor(b.maxZ - 1.0E-5D); z++) {
                if (!LatticeMarkerBlock.is(level.getBlockState(m.set(x, y, z)))) continue;
                for (Hit h : behind(w, cellOf(level, m), sole)) if (fresh(level, e, h, event)) out.add(h);
            }
        }
        return out;
    }

    /** A body on the ground (vanilla's {@code stepOn} turn): magma of another scale under its feet. */
    public static void stepOn(Entity e) {
        if (!(e.level() instanceof ServerLevel level) || !e.isAlive()) return;
        double size = Bodies.size(e);
        for (Hit h : underFeet(level, e, 1)) {
            if (!(h.state().getBlock() instanceof MagmaBlock) || !acts(Effect.HARM, Math.scalb(1.0D, h.k()), size)) continue;
            h.state().getBlock().stepOn(h.level(), h.pos(), h.state(), e);
        }
    }

    /**
     * A body landing ({@code fallOn} turn) with {@code fallDistance} in its level's units: farmland of another scale
     * under its feet is trampled by vanilla's test in the farmland's blocks (fall distance and body volume converted).
     */
    public static void fallOn(Entity e, double fallDistance) {
        if (!(e.level() instanceof ServerLevel level) || !e.isAlive() || !(e instanceof LivingEntity)) return;
        int kl = latticeOf(level);
        for (Hit h : underFeet(level, e, 2)) {
            if (!(h.state().getBlock() instanceof FarmlandBlock farmland)) continue;
            double f = Math.scalb(1.0D, kl - h.k()); // body units -> farmland blocks
            float fd = (float) (fallDistance * f);
            double width = e.getBbWidth() * f, height = e.getBbHeight() * f;
            ServerLevel world = level instanceof LatticeLevel l ? l.parent() : level;
            boolean griefing = e instanceof Player || world.getGameRules().get(GameRules.MOB_GRIEFING);
            if (h.level().getRandom().nextFloat() < fd - 0.5F && griefing && width * width * height > 0.512F)
                farmland.turnToBaseBlock(e, h.state(), h.level(), h.pos());
        }
    }
}
