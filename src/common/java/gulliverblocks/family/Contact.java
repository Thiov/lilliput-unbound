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
//#if MC >= 1.21.2
import net.minecraft.world.entity.InsideBlockEffectApplier;
//#else
//$$
//#endif
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.LavaCauldronBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.WitherRoseBlock;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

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
 *
 * The client runs the part that moves a body ({@link #moves}: cobwebs, powder snow, berry bushes, honey) on its own
 * cells (round 13, D531): a player's movement is its client's, so without it scaled cobwebs held no player at all.
 */
public final class Contact {
    private Contact() {}

    /** What a block does on contact, for the size rule. */
    public enum Effect { NONE, HARM, SPINES, HOLD, TRAMPLE, CRUSH, TOUCH, SURFACE, PRESS }

    /**
     * Gulliver's tiny size (0.3): a body smaller than this part of a pressure plate is too light to press it
     * (Gulliver's {@code MixinPressurePlateTinyIgnore} for normal plates, relative to the plate here; D403).
     */
    public static final double PLATE_WEIGHT = 0.3D;

    /** Gulliver's prick-proof size (#41): a body at least this many times a spiny block doesn't feel it. */
    public static final double PRICK_PROOF = 4.0D;

    public static Effect effect(Block b) {
        if (b instanceof CactusBlock || b instanceof SweetBerryBushBlock || b instanceof PointedDripstoneBlock) return Effect.SPINES;
        if (b instanceof BaseFireBlock || b instanceof CampfireBlock || b instanceof MagmaBlock || b instanceof WitherRoseBlock
                || b instanceof LavaCauldronBlock) return Effect.HARM;
        if (b instanceof WebBlock || b instanceof PowderSnowBlock || b instanceof HoneyBlock) return Effect.HOLD;
        if (b instanceof FarmlandBlock) return Effect.TRAMPLE;
        if (b instanceof TurtleEggBlock) return Effect.CRUSH;
        if (b instanceof RedStoneOreBlock || b instanceof SculkSensorBlock || b instanceof SculkShriekerBlock) return Effect.TOUCH;
        if (b instanceof SlimeBlock) return Effect.SURFACE;
        if (b instanceof net.minecraft.world.level.block.BasePressurePlateBlock) return Effect.PRESS;
        return Effect.NONE;
    }

    /** The size rule (D368) for a block of edge {@code block} and a body of size {@code body} (world blocks). */
    public static boolean acts(Effect e, double block, double body) {
        double eps = 1e-9D;
        return switch (e) {
            case HARM -> block * 8.0D >= body * (1.0D - eps);
            case SPINES -> body < block * PRICK_PROOF * (1.0D - eps);
            case HOLD -> block * 2.0D >= body * (1.0D - eps);
            case CRUSH -> body * 2.0D >= block * (1.0D - eps);
            case PRESS -> body >= block * PLATE_WEIGHT * (1.0D - eps);
            case TRAMPLE, TOUCH, SURFACE -> true;
            case NONE -> false;
        };
    }

    /** A real block behind a marker: its level (the server's or the client's), position, state and lattice. */
    public record Hit(Level at, BlockPos pos, BlockState state, int k) {
        /** The server's level. */
        ServerLevel level() {
            return (ServerLevel) at;
        }
    }

    /** The client's cells: the real blocks behind the marker at {@code pos}, within a world box (ClientFrames). */
    public interface ClientCells {
        List<Hit> behind(Level level, BlockPos pos, AABB box);
    }

    public static volatile @Nullable ClientCells client;

    /** The contacts that change how a body moves: the client runs these too, with vanilla's numbers. */
    private static boolean moves(Block b) {
        return b instanceof WebBlock || b instanceof PowderSnowBlock || b instanceof SweetBerryBushBlock || b instanceof HoneyBlock;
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

    /** Whether a body is heavy enough for a pressure plate of lattice {@code k} (D403). */
    public static boolean presses(int k, Entity e) {
        return acts(Effect.PRESS, Math.scalb(1.0D, k), Bodies.size(e));
    }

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
        return behind(w, cell, box, false);
    }

    /** {@code any}: every real non-air block, not only those with a contact effect (a landing's block). */
    private static List<Hit> behind(LatticeWorld w, Cell cell, AABB box, boolean any) {
        List<Hit> out = new ArrayList<>(2);
        Info<BlockState> info = w.classify(cell.k(), cell.x(), cell.y(), cell.z());
        if (info.kind() == Kind.COVERED) {
            add(w, info.owner(), info.state(), out, any);
        } else if (info.kind() == Kind.SPLIT) {
            for (int i = 0; i < 8; i++) collect(w, cell.child(i), box, out, 0, any);
        }
        return out;
    }

    private static void collect(LatticeWorld w, Cell c, AABB box, List<Hit> out, int depth, boolean any) {
        if (c.k() < w.minLattice() || !touches(c, box)) return;
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        if (info.kind() == Kind.REAL) {
            add(w, c, info.state(), out, any);
        } else if (info.kind() == Kind.SPLIT && depth < 8) {
            for (int i = 0; i < 8; i++) collect(w, c.child(i), box, out, depth + 1, any);
        }
    }

    private static void add(LatticeWorld w, Cell c, BlockState state, List<Hit> out, boolean any) {
        if (state == null || state.isAir() || LatticeMarkerBlock.is(state) || (!any && effect(state.getBlock()) == Effect.NONE)) return;
        LatticeWorld.At at = w.at(c);
        if (at == null) return;
        BlockState real = at.level().getBlockState(at.pos());
        if (real.getBlock() != state.getBlock()) return;
        out.add(new Hit(at.level(), at.pos(), real, c.k()));
    }

    // ------------------------------------------------------------------ the three contacts

    /** {@code LatticeMarkerBlock.entityInside}: the body's box is inside a marker cell. */
    //#if MC >= 1.21.2
    public static void inside(Level level, BlockPos pos, Entity e, InsideBlockEffectApplier applier, boolean precise) {
    //#else
    //$$ public static void inside(Level level, BlockPos pos, Entity e) {
    //#endif
        if (!e.isAlive()) return;
        AABB box = toWorld(level, e.getBoundingBox().deflate(1.0E-5F));
        ServerLevel sl = level instanceof ServerLevel server ? server : null;
        List<Hit> hits;
        if (sl != null) {
            LatticeWorld w = worldOf(sl);
            if (w == null) return;
            hits = behind(w, cellOf(sl, pos), box);
        } else {
            ClientCells cells = client;
            if (cells == null) return;
            hits = cells.behind(level, pos, box);
        }
        double size = Bodies.size(e);
        for (Hit h : hits) {
            Effect eff = effect(h.state().getBlock());
            Block b = h.state().getBlock();
            if (sl == null && !moves(b)) continue;
            if (eff == Effect.TRAMPLE || eff == Effect.CRUSH || eff == Effect.TOUCH || eff == Effect.SURFACE || b instanceof MagmaBlock
                    || b instanceof PointedDripstoneBlock) continue;
            if (!acts(eff, Math.scalb(1.0D, h.k()), size) || !(b instanceof PowderSnowBlock || inShape(h, e, box)) || (sl != null && !fresh(sl, e, h, 0))) continue;
            if (b instanceof HoneyBlock) {
                honey(h, level, e);
                continue;
            }
            if (h.state().getBlock() instanceof PowderSnowBlock && e instanceof LivingEntity) {
                // vanilla holds a living body only when its feet are in the snow (its "in block"): read at the snow's scale
                AABB feet = toLevel(h.at(), feet(level, e));
                BlockPos snow = h.pos();
                if (!feet.intersects(snow.getX(), snow.getY(), snow.getZ(), snow.getX() + 1, snow.getY() + 1, snow.getZ() + 1)) continue;
                if (sl == null) {
                    // vanilla's hold only: its flakes are placed by the body's coordinates, which are another level's here
                    e.makeStuckInBlock(h.state(), new Vec3(0.9D, 1.5D, 0.9D));
                    continue;
                }
                EntityFrameAccessor a = (EntityFrameAccessor) e;
                a.gb$setInBlockState(h.state());
                try {
                    h.state().entityInside(h.at(), h.pos(), e, applier, precise);
                } finally {
                    a.gb$setInBlockState(null);
                }
                continue;
            }
            if (eff == Effect.SPINES) {
                // Lilliput's rule decided (D388): Gulliver's absolute prick-proof size doesn't override it for scaled spines
                PRICKING.set(Boolean.TRUE);
                try {
                    h.state().entityInside(h.at(), h.pos(), e, applier, precise);
                } finally {
                    PRICKING.remove();
                }
                continue;
            }
            //#if MC >= 1.21.2
            h.state().entityInside(h.at(), h.pos(), e, applier, precise);
            //#else
            //$$ // a block that tests the body's coordinates (a cauldron's content) gets its box in the block's units
            //$$ INSIDE_BOX.set(toLevel(h.at(), box));
            //$$ try {
            //$$     h.state().entityInside(h.at(), h.pos(), e);
            //$$ } finally {
            //$$     INSIDE_BOX.remove();
            //$$ }
            //#endif
        }
    }
    //#if MC < 1.21.2
    //$$
    //$$ private static final ThreadLocal<AABB> INSIDE_BOX = new ThreadLocal<>();
    //$$
    //$$ /** Before 1.21.5, during a contact across scales: the body's box in the touched block's units (MixinCauldronContentClassic). */
    //$$ public static @Nullable AABB insideBox() {
    //$$     return INSIDE_BOX.get();
    //$$ }
    //#endif

    private static final ThreadLocal<Boolean> PRICKING = new ThreadLocal<>();

    /**
     * Whether spines of another scale are pricking now, by Lilliput's relative rule (D368/D388): Gulliver's prick-proof
     * test (#41, by absolute size) then stands aside; it still decides for spines of the body's own level.
     */
    public static boolean pricking() {
        return PRICKING.get() != null;
    }

    /** Vanilla's entity-inside test (D385): the block's entity-inside shape, not its whole cell (a cauldron's content). */
    //#if MC >= 1.21.2
    private static boolean inShape(Hit h, Entity e, AABB worldBox) {
        VoxelShape shape = h.state().getEntityInsideCollisionShape(h.at(), h.pos(), e);
        if (shape == Shapes.block()) return true;
        AABB local = toLevel(h.at(), worldBox);
        for (AABB a : shape.move(h.pos()).toAabbs()) if (a.intersects(local)) return true;
        return false;
    }
    //#else
    //$$ private static boolean inShape(Hit h, Entity e, AABB worldBox) {
    //$$     return true; // before 1.21.5 the whole cell: a block that cares tests its own content (a cauldron), as in vanilla
    //$$ }
    //#endif

    /** A world box in the units of a block's level. */
    private static AABB toLevel(Level level, AABB box) {
        if (!(level instanceof FrameSpace f)) return box;
        return new AABB(ScaleFrame.toFrame(f, new Vec3(box.minX, box.minY, box.minZ)), ScaleFrame.toFrame(f, new Vec3(box.maxX, box.maxY, box.maxZ)));
    }

    private static Vec3 toLevel(Level level, Vec3 world) {
        return level instanceof FrameSpace f ? ScaleFrame.toFrame(f, world) : world;
    }

    private static Vec3 pointToWorld(Level level, Vec3 p) {
        return level instanceof FrameSpace f ? ScaleFrame.toWorld(f, p) : p;
    }

    /**
     * Honey's slide (D385): vanilla's {@code isSlidingDown} measured in the honey's blocks (the body's position and
     * width converted), the slide itself (speed capped, fall distance reset) in the body's own units, as on honey of
     * its own scale.
     */
    private static void honey(Hit h, Level bodyLevel, Entity e) {
        if (e.onGround()) return;
        Vec3 p = toLevel(h.at(), pointToWorld(bodyLevel, e.position()));
        if (p.y > h.pos().getY() + 0.9375D - 1.0E-7D) return;
        Vec3 d = e.getDeltaMovement();
        double old = d.y / 0.98F + 0.08D;
        if (old >= -0.08D) return;
        double width = e.getBbWidth() * Math.scalb(1.0D, latticeOf(bodyLevel) - h.k());
        double dx = Math.abs(h.pos().getX() + 0.5D - p.x), dz = Math.abs(h.pos().getZ() + 0.5D - p.z), overlap = 0.4375D + width / 2.0D;
        if (!(dx + 1.0E-7D > overlap || dz + 1.0E-7D > overlap)) return;
        double r = old < -0.13D ? -0.05D / old : 1.0D;
        e.setDeltaMovement(d.x * r, (-0.05D - 0.08D) * 0.98F, d.z * r);
        e.resetFallDistance();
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
            Block b = h.state().getBlock();
            Effect eff = effect(b);
            if (!(b instanceof MagmaBlock || eff == Effect.CRUSH || eff == Effect.TOUCH) || !acts(eff, Math.scalb(1.0D, h.k()), size)) continue;
            if (b instanceof SculkSensorBlock) {
                sensor(h, level, e);
                continue;
            }
            b.stepOn(h.level(), h.pos(), h.state(), e);
        }
    }

    /** A sculk sensor stepped on (D385): vanilla's step vibration, its source the body's position in the sensor's level. */
    private static void sensor(Hit h, Level bodyLevel, Entity e) {
        if (!SculkSensorBlock.canActivate(h.state()) || e.getType() == net.minecraft.world.entity.EntityTypes.WARDEN) return;
        if (h.level().getBlockEntity(h.pos()) instanceof SculkSensorBlockEntity s
                && s.getVibrationUser().canReceiveVibration(h.level(), h.pos(), GameEvent.STEP, GameEvent.Context.of(h.state())))
            s.getListener().forceScheduleVibration(h.level(), GameEvent.STEP, GameEvent.Context.of(e), toLevel(h.level(), pointToWorld(bodyLevel, e.position())));
    }

    // ------------------------------------------------------------------ surfaces and landing (D385)

    /** The real block under a body's sole when that cell is a marker (D45's surface, client and server), else null. */
    public static @Nullable BlockState sole(Entity e) {
        Level level = e.level();
        BlockPos pos = BlockPos.containing(e.getX(), e.getBoundingBox().minY - 1.0E-4D, e.getZ());
        BlockState st = level.getBlockState(pos);
        if (!LatticeMarkerBlock.is(st)) return null;
        BlockState real = gulliverblocks.frame.Surfaces.surface(level, pos, st);
        return real == st || LatticeMarkerBlock.is(real) ? null : real;
    }

    /** A body on the ground on slime of another scale is slowed as on slime (vanilla's {@code stepOn}, movement only). */
    public static void slimeStep(Entity e) {
        BlockState s = sole(e);
        if (s != null && s.getBlock() instanceof SlimeBlock slime) slime.stepOn(e.level(), e.blockPosition(), s, e);
    }

    /** The block a body bounces off: the surface under its sole (slime of another scale bounces, D45). */
    public static BlockState bounce(Entity e, BlockState vanilla) {
        BlockState s = sole(e);
        return s == null ? vanilla : s;
    }

    /**
     * Vanilla's {@code fallOn} for a landing (D385): when the cell under the body's sole is a marker, the real block
     * under its centre (or the first under its sole) decides, in its own level: slime and honey cushion, hay and beds
     * reduce, a stalagmite tip impales (the spines rule), turtle eggs crack (the crush rule). Farmland's trampling is
     * {@link #fallOn}'s; here it falls like any block. Otherwise vanilla's call.
     */
    public static void land(Block block, Level level, BlockState state, BlockPos pos, Entity e, double fd) {
        Hit h = level instanceof ServerLevel sl && e.isAlive() ? landing(sl, e) : null;
        if (h != null) {
            Block b = h.state().getBlock();
            Effect eff = effect(b);
            // spikes and eggs keep their rules; a landing on anything else is a surface's (D45), honey's slide aside
            Effect rule = eff == Effect.SPINES || eff == Effect.CRUSH || (eff == Effect.HOLD && !(b instanceof HoneyBlock)) ? eff : Effect.SURFACE;
            if (acts(rule, Math.scalb(1.0D, h.k()), Bodies.size(e))) {
                if (b instanceof FarmlandBlock) e.causeFallDamage(fd, 1.0F, e.damageSources().fall());
                else b.fallOn(h.level(), h.state(), h.pos(), e, fd);
                return;
            }
        }
        block.fallOn(level, state, pos, e, fd);
    }

    private static @Nullable Hit landing(ServerLevel level, Entity e) {
        LatticeWorld w = worldOf(level);
        if (w == null) return null;
        AABB b = e.getBoundingBox();
        double eps = 1.0E-4D;
        BlockPos pos = BlockPos.containing(e.getX(), b.minY - eps, e.getZ());
        if (!LatticeMarkerBlock.is(level.getBlockState(pos))) return null;
        AABB sole = toWorld(level, new AABB(b.minX + 1.0E-5D, b.minY - eps, b.minZ + 1.0E-5D, b.maxX - 1.0E-5D, b.minY, b.maxZ - 1.0E-5D));
        Vec3 c = pointToWorld(level, new Vec3(e.getX(), b.minY - eps, e.getZ()));
        Hit first = null;
        for (Hit h : behind(w, cellOf(level, pos), sole, true)) {
            Cell cell = cellOf(h.level(), h.pos());
            if (touches(cell, new AABB(c, c).inflate(1.0E-6D))) return h;
            if (first == null) first = h;
        }
        return first;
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
            if (!(h.level().getRandom().nextFloat() < fd - 0.5F) || !(width * width * height > 0.512F)) continue;
            //#if NEOFORGE
            // NeoForge's own rules (D386): griefing by its event, the entity's canTrample where a mod overrides it, the trample event
            boolean griefing = e instanceof Player p ? !world.getServer().isUnderSpawnProtection(h.level(), h.pos(), p)
                    : net.neoforged.neoforge.event.EventHooks.canEntityGrief(world, e);
            if (!griefing || (OWN_TRAMPLE.get(e.getClass()) && !e.canTrample(h.level(), h.state(), h.pos(), fd))) continue;
            net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent event =
                    new net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent(h.level(), h.pos(), h.state(), fd, e);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled()) continue;
            //#elif FORGE && MC >= 1.21.2
            //$$ // Forge's own rules (D386), as NeoForge's above
            //$$ boolean griefing = e instanceof Player p ? !world.getServer().isUnderSpawnProtection(h.level(), h.pos(), p)
            //$$         : net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(world, e);
            //$$ if (!griefing || (OWN_TRAMPLE.get(e.getClass()) && !e.canTrample(h.level(), h.state(), h.pos(), fd))) continue;
            //$$ if (net.minecraftforge.event.level.BlockEvent.FarmlandTrampleEvent.BUS.post(
            //$$         new net.minecraftforge.event.level.BlockEvent.FarmlandTrampleEvent(h.level(), h.pos(), h.state(), fd, e))) continue;
            //#elif FORGE
            //$$ // Forge's own rules (D386), as NeoForge's above
            //$$ boolean griefing = e instanceof Player p ? !world.getServer().isUnderSpawnProtection(h.level(), h.pos(), p)
            //$$         : net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(world, e);
            //$$ if (!griefing || (OWN_TRAMPLE.get(e.getClass()) && !e.canTrample(h.state(), h.pos(), fd))) continue;
            //$$ if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.level.BlockEvent.FarmlandTrampleEvent(h.level(), h.pos(), h.state(), fd, e))) continue;
            //#else
            //$$ if (!(e instanceof Player || world.getGameRules().get(GameRules.MOB_GRIEFING))) continue;
            //#endif
            //#if MC >= 26.3
            farmland.turnToBaseBlock(e, h.state(), h.level(), h.pos());
            //#else
            //$$ FarmlandBlock.turnToDirt(e, h.state(), h.level(), h.pos());
            //#endif
        }
    }

    //#if NEOFORGE || FORGE
    /** Whether an entity class overrides NeoForge's {@code canTrample} (vanilla's test in its own units otherwise; ours is in the farmland's). */
    private static final ClassValue<Boolean> OWN_TRAMPLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                //#if NEOFORGE || MC >= 1.21.2
                return type.getMethod("canTrample", ServerLevel.class, BlockState.class, BlockPos.class, double.class).getDeclaringClass() != Entity.class;
                //#else
                //$$ Class<?> owner = type.getMethod("canTrample", BlockState.class, BlockPos.class, float.class).getDeclaringClass();
                //$$ return owner != Entity.class && !owner.isInterface();
                //#endif
            } catch (NoSuchMethodException ex) {
                return false;
            }
        }
    };
    //#endif
}
