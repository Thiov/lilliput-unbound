package gulliverblocks.hands;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.item.ChiselItem;
import gulliverblocks.item.HandlingLaw;
import gulliverblocks.item.WandItem;
import gulliverblocks.item.ItemLaws;
import gulliverblocks.lattice.Divisibility;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import gulliverblocks.lattice.octree.LatticeOctree.Info;
import gulliverblocks.lattice.octree.LatticeOctree.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Hands (DESIGN.md 9, 12.2): breaking, placing and using blocks of any
 * lattice, server side. Every action runs vanilla in the lattice it concerns
 * with the player frame-shifted into it ({@link ScaleFrame#enterIn}).
 */
public final class Hands {
    /** Vanilla's "block broken" threshold for held-down mining. */
    public static final float BROKEN = 0.7F;

    private Hands() {}

    /** What one mining action takes (9.2). */
    public enum Mode {
        /** the hit block, whole (matching, finer, indivisible or big blocks) */
        WHOLE,
        /** the body's lattice piece of a divisible coarser block, after splitting it down */
        CHIP,
        /** the whole body-lattice cell's subtree of much finer content */
        SWEEP
    }

    public record Target(Mode mode, Cell cell) {
    }

    // ------------------------------------------------------------------ frames

    /** Runs {@code action} with the player framed in {@code level} (as is for the world); {@code fallback} when it can't be framed. */
    public static <T> T framed(ServerPlayer p, ServerLevel level, Supplier<T> action, T fallback) {
        if (!(level instanceof LatticeLevel l)) return level == p.level() ? action.get() : fallback;
        if (!ScaleFrame.enterIn(p, l)) return fallback;
        try {
            return action.get();
        } finally {
            ScaleFrame.exit(p);
        }
    }

    /** The lattice the body acts in: its size's lattice, clamped to the enabled ones. */
    public static int bodyLattice(ServerPlayer p, LatticeWorld w) {
        return Math.max(w.minLattice(), Math.min(w.maxLattice(), Bodies.latticeFor(Bodies.size(p))));
    }

    private static ServerLevel world(ServerPlayer p) {
        return (ServerLevel) p.level();
    }

    // ------------------------------------------------------------------ reach (9.1)

    /**
     * Reach in the player's frame units: vanilla's block interaction range
     * (+1, vanilla's server slack) in body-lattice blocks. With Gulliver the
     * attribute is already scaled; test bodies scale it here.
     */
    public static boolean inReach(ServerPlayer p, Vec3 worldHit) {
        Double test = Bodies.testSize(p);
        double range = (p.blockInteractionRange() + 1.0D) * (test == null ? 1.0D : test);
        return p.getEyePosition().distanceToSqr(worldHit) <= range * range;
    }

    // ------------------------------------------------------------------ breaking (9.2)

    /**
     * What mining {@code cell} at {@code hit} (world point on its face)
     * takes. A chisel in the main hand makes the body act at the chisel's
     * cut lattice (9.4, D124).
     */
    public static Target target(ServerPlayer p, LatticeWorld w, Cell cell, Vec3 hit, Direction face) {
        int ke = bodyLattice(p, w);
        int cut = ChiselItem.cut(p.getMainHandItem(), w.minLattice());
        boolean divisible = false;
        if (cell.k() <= 0) {
            LatticeWorld.At at = w.at(cell);
            divisible = at != null && !at.state().isAir() && Divisibility.divisible(at.state());
        }
        return switch (Aim.mode(ke, cut, cell.k(), divisible)) {
            case SWEEP -> new Target(Mode.SWEEP, cell.ancestor(ke));
            case CHIP -> new Target(Mode.CHIP, containing(Aim.pieceLattice(ke, cut), inside(hit, face, cell.k())));
            default -> new Target(Mode.WHOLE, cell);
        };
    }

    /** A point just inside the hit block of lattice k, behind its face. */
    static Vec3 inside(Vec3 hit, Direction face, int k) {
        double d = Aim.nudge(k);
        return hit.subtract(face.getStepX() * d, face.getStepY() * d, face.getStepZ() * d);
    }

    static Cell containing(int k, Vec3 world) {
        return Aim.containing(k, world.x, world.y, world.z);
    }

    /** The world block a hit is reported at to the loader's events (D120). */
    public static BlockPos worldPos(LatticeBlockHitResult hit) {
        Vec3 in = inside(hit.getLocation(), hit.getDirection(), hit.lattice());
        int[] c = Aim.worldCells(hit.cell(), in.x, in.y, in.z).get(0);
        return new BlockPos(c[0], c[1], c[2]);
    }

    static List<BlockPos> worldCells(Cell taken, Vec3 in) {
        List<BlockPos> out = new ArrayList<>();
        for (int[] c : Aim.worldCells(taken, in.x, in.y, in.z)) out.add(new BlockPos(c[0], c[1], c[2]));
        return out;
    }

    /**
     * Break progress per tick for the block of {@code cell}: vanilla's
     * {@code getDestroyProgress} in its lattice with the player framed, times
     * the ratio law s_tool / s_block. The world hook of P6 applies the ratio
     * law for lattice 0 inside {@code Player.getDestroySpeed}; it is replaced
     * here by the block's lattice (both factors are exact powers of two for
     * tools, so the exchange is exact).
     */
    public static float progress(ServerPlayer p, Cell cell) {
        LatticeWorld w = LatticeWorld.of(world(p));
        LatticeWorld.At at = w.at(cell);
        if (at == null) return 0.0F;
        BlockState state = at.level().getBlockState(at.pos());
        if (state.isAir()) return 0.0F;
        float raw = framed(p, at.level(), () -> state.getDestroyProgress(p, at.level(), at.pos()), 0.0F);
        if (cell.k() == 0) return raw;
        double hooked = ItemLaws.miningFactor(p, state, 0);
        return (float) (raw / hooked * ItemLaws.miningFactor(p, state, cell.k()));
    }

    /** Progress per tick of a whole mining action (the hardest piece of a sweep). */
    public static float progress(ServerPlayer p, Target t) {
        if (t.mode() != Mode.SWEEP) {
            if (t.mode() == Mode.CHIP) {
                // the piece is the coarser block's own state at the body's lattice
                LatticeWorld w = LatticeWorld.of(world(p));
                Info<BlockState> info = w.classify(t.cell().k(), t.cell().x(), t.cell().y(), t.cell().z());
                if (info.kind() == Kind.COVERED) return chipProgress(p, w, t.cell(), info);
            }
            return progress(p, t.cell());
        }
        float min = Float.MAX_VALUE;
        for (Cell c : pieces(LatticeWorld.of(world(p)), t.cell())) min = Math.min(min, progress(p, c));
        return min == Float.MAX_VALUE ? 0.0F : min;
    }

    /** Progress of a chip before it is split off: vanilla for the coarser block's state, at the body's lattice. */
    private static float chipProgress(ServerPlayer p, LatticeWorld w, Cell piece, Info<BlockState> info) {
        LatticeWorld.At owner = w.at(info.owner());
        if (owner == null) return 0.0F;
        BlockState state = info.state();
        float raw = framed(p, owner.level(), () -> state.getDestroyProgress(p, owner.level(), owner.pos()), 0.0F);
        return (float) (raw / ItemLaws.miningFactor(p, state, 0) * ItemLaws.miningFactor(p, state, piece.k()));
    }

    /** The real non-air blocks inside a cell's subtree (a sweep's pieces). */
    public static List<Cell> pieces(LatticeWorld w, Cell top) {
        List<Cell> out = new ArrayList<>();
        collect(w, top, out);
        return out;
    }

    private static void collect(LatticeWorld w, Cell c, List<Cell> out) {
        Info<BlockState> info = w.classify(c.k(), c.x(), c.y(), c.z());
        if (info.kind() == Kind.REAL) {
            if (!info.state().isAir()) out.add(c);
        } else if (info.kind() == Kind.SPLIT && c.k() - 1 >= w.minLattice()) {
            for (int i = 0; i < 8; i++) collect(w, c.child(i), out);
        }
    }

    /**
     * Breaks what mining {@code hit} takes (9.2): the block whole, the chip,
     * or the sweep. Drops come from vanilla in the block's lattice and are
     * exported at its scale (P5). The loader's break events are fired first,
     * for the world blocks the action touches (D120); a cancelled event
     * leaves everything as it was. True when anything was broken.
     */
    public static boolean breakBlock(ServerPlayer p, LatticeBlockHitResult hit) {
        ServerLevel world = world(p);
        LatticeWorld w = LatticeWorld.of(world);
        Target t = target(p, w, hit.cell(), hit.getLocation(), hit.getDirection());
        LatticeWorld.At at = w.at(hit.cell());
        if (at == null) return false;
        BlockState state = at.level().getBlockState(at.pos());
        BlockEntity be = at.level().getBlockEntity(at.pos());
        List<BlockPos> touched = worldCells(t.cell(), inside(hit.getLocation(), hit.getDirection(), hit.lattice()));
        HandEvents events = HandEvents.get();
        for (BlockPos pos : touched) if (!events.allowBreak(p, world, pos, state, be)) return false;
        boolean broke;
        gulliverblocks.matter.Carry.begin(p); // drops too big for the body come out at its scale (D247)
        try {
        switch (t.mode()) {
            case CHIP -> broke = chip(w, hit.cell(), t.cell()) && destroy(p, w, t.cell(), true);
            case SWEEP -> {
                broke = false;
                boolean wear = true;
                for (Cell c : pieces(w, t.cell())) {
                    if (destroy(p, w, c, wear)) {
                        broke = true;
                        wear = false;
                    }
                }
            }
            default -> broke = destroy(p, w, t.cell(), true);
        }
        } finally {
            gulliverblocks.matter.Carry.end();
        }
        if (broke) events.afterBreak(p, world, touched.get(0), state, be);
        return broke;
    }

    /** Splits a divisible block (lattice &lt;= 0) down to {@code piece}'s lattice around it (D18: splitting is part of the removal). */
    static boolean chip(LatticeWorld w, Cell block, Cell piece) {
        if (block.k() > 0 || piece.k() >= block.k()) return false;
        for (int j = block.k(); j > piece.k(); j--) {
            Cell a = piece.ancestor(j);
            Info<BlockState> info = w.classify(a.k(), a.x(), a.y(), a.z());
            if (info.kind() == Kind.SPLIT) continue;
            if (info.kind() != Kind.REAL || info.state().isAir() || !Divisibility.divisible(info.state())) return false;
            w.octree().split(a, info.state());
        }
        return true;
    }

    /** Vanilla's {@code ServerPlayerGameMode.destroyBlock} in the cell's lattice with the player framed. */
    public static boolean destroy(ServerPlayer p, LatticeWorld w, Cell cell, boolean wear) {
        LatticeWorld.At at = w.at(cell);
        if (at == null) return false;
        ServerLevel level = at.level();
        BlockPos pos = at.pos();
        return framed(p, level, () -> {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) return false;
            BlockEntity be = level.getBlockEntity(pos);
            Block block = state.getBlock();
            if (block instanceof GameMasterBlock && !p.canUseGameMasterBlocks()) return false;
            if (p.blockActionRestricted(level, pos, p.gameMode.getGameModeForPlayer())) return false;
            if (!p.getMainHandItem().canDestroyBlock(state, level, pos, p)) return false;
            BlockState adjusted = block.playerWillDestroy(level, pos, state, p);
            boolean changed = level.removeBlock(pos, false);
            if (changed) block.destroy(level, pos, adjusted);
            if (p.preventsBlockDrops()) return changed;
            ItemStack tool = p.getMainHandItem();
            ItemStack with = tool.copy();
            boolean drops = p.hasCorrectToolForDrops(adjusted);
            if (wear) tool.mineBlock(level, adjusted, pos, p);
            if (changed && drops) block.playerDestroy(level, p, pos, adjusted, be, with);
            return changed;
        }, false);
    }

    // ------------------------------------------------------------------ placing (9.3)

    /**
     * Places the held scaled block item inside the frame of its lattice:
     * vanilla's {@code BlockItem.useOn} with the hit mapped into that
     * lattice; the guard of the lattice level (D20) applies the ownership
     * rules (splitting coarse air, refusing occupied volume).
     */
    public static InteractionResult place(ServerPlayer p, InteractionHand hand, LatticeBlockHitResult hit) {
        ItemStack stack = p.getItemInHand(hand);
        if (!(stack.getItem() instanceof BlockItem) || !p.mayBuild()) return InteractionResult.PASS;
        int ki = ItemScale.of(stack);
        if (!HandlingLaw.canUse(HandlingLaw.ratio(ki, Bodies.size(p)))) return InteractionResult.FAIL;
        LatticeWorld w = LatticeWorld.of(world(p));
        if (ki < w.minLattice() || ki > w.maxLattice()) return InteractionResult.FAIL;
        Cell clicked = containing(ki, inside(hit.getLocation(), hit.getDirection(), Math.min(ki, hit.lattice())));
        ServerLevel level = ki == 0 ? world(p) : w.levelOrCreate(ki, clicked.x(), clicked.z());
        if (level == null) return InteractionResult.FAIL;
        BlockPos pos = level instanceof LatticeLevel l ? l.levelPos(clicked.x(), clicked.y(), clicked.z())
                : new BlockPos(clicked.x(), clicked.y(), clicked.z());
        Vec3 loc = level instanceof LatticeLevel l ? ScaleFrame.toFrame(l, hit.getLocation()) : hit.getLocation();
        BlockHitResult framedHit = new BlockHitResult(loc, hit.getDirection(), pos, hit.isInside());
        return framed(p, level, () -> stack.useOn(new UseOnContext(p, hand, framedHit)), InteractionResult.FAIL);
    }

    // ------------------------------------------------------------------ using (9.5)

    /** Whether a body may use (levers, containers) a block of lattice k: 1/8 &lt;= q &lt;= 8 (12.2). */
    public static boolean mayUse(ServerPlayer p, int k) {
        return Aim.mayOperate(Math.scalb(1.0D, k) / Bodies.size(p), Aim.Operate.USE, false);
    }

    /** What operating a block is in 12.2's table: pushing (doors, trapdoors, fence gates), sleeping (beds), else using. */
    public static Aim.Operate operation(BlockState state) {
        Block b = state.getBlock();
        if (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock) return Aim.Operate.PUSH;
        if (b instanceof AbstractBedBlock) return Aim.Operate.SLEEP;
        return Aim.Operate.USE;
    }

    /**
     * 12.2 for a right click on a block of lattice k (0 = a block of the
     * world): use and menus at 1/8 &lt;= q &lt;= 8, doors, trapdoors and fence
     * gates by the push rule (q &lt;= 2), beds only in the body's own lattice.
     * Runs on both sides (the client predicts with it).
     */
    public static boolean mayOperate(Player p, BlockState state, int k) {
        double size = Bodies.size(p);
        if (k == 0 && size == 1.0D) return true;
        return Aim.mayOperate(Math.scalb(1.0D, k) / size, operation(state), Bodies.latticeFor(size) == k);
    }

    /**
     * Right click on a lattice block (or, from a client that targets through
     * lattices, a block of the world): the loader's use event for the world
     * block it touches, the Lattice Wand, the block's {@code useItemOn} /
     * {@code useWithoutItem} in its lattice with the player framed (menus
     * get that level's {@code ContainerLevelAccess} from vanilla), else
     * placing the held block item in its own lattice.
     */
    public static InteractionResult use(ServerPlayer p, InteractionHand hand, LatticeBlockHitResult hit) {
        ServerLevel world = world(p);
        LatticeWorld w = LatticeWorld.of(world);
        LatticeWorld.At at = w.at(hit.cell());
        if (at == null) return InteractionResult.FAIL;
        HandEvents.Use verdict = HandEvents.get().beforeUse(p, world, hand,
                new BlockHitResult(hit.getLocation(), hit.getDirection(), worldPos(hit), hit.isInside()));
        if (verdict.cancelled() != null) return verdict.cancelled();
        ServerLevel level = at.level();
        ItemStack stack = p.getItemInHand(hand);
        if (verdict.item() && stack.getItem() instanceof WandItem && !p.getCooldowns().isOnCooldown(stack))
            return Wand.use(p, w, hit, p.isSecondaryUseActive());
        boolean hands = !p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty();
        if (verdict.block() && mayOperate(p, level.getBlockState(at.pos()), hit.lattice()) && !(p.isSecondaryUseActive() && hands)) {
            Vec3 loc = level instanceof LatticeLevel l ? ScaleFrame.toFrame(l, hit.getLocation()) : hit.getLocation();
            BlockHitResult framedHit = new BlockHitResult(loc, hit.getDirection(), at.pos(), hit.isInside());
            InteractionResult r = framed(p, level, () -> {
                BlockState state = level.getBlockState(at.pos());
                InteractionResult itemUse = state.useItemOn(p.getItemInHand(hand), level, p, hand, framedHit);
                if (itemUse.consumesAction()) return itemUse;
                if (itemUse instanceof InteractionResult.TryEmptyHandInteraction && hand == InteractionHand.MAIN_HAND) {
                    InteractionResult use = state.useWithoutItem(level, p, framedHit);
                    if (use.consumesAction()) return use;
                }
                return InteractionResult.PASS;
            }, InteractionResult.FAIL);
            // a bed's sleeper list is the world's: the framed call updated the (playerless) lattice level's
            if (p.isSleeping() && level != world) world.updateSleepingPlayerList();
            if (r.consumesAction()) return r;
        }
        // block items are placed, every other item is used on the block (round 3, matter/ItemUse)
        if (verdict.item() && !stack.isEmpty()) return gulliverblocks.matter.ItemUse.held(p, hand, hit);
        return InteractionResult.PASS;
    }

    /**
     * A menu's distance check for a block of a lattice level (9.5): vanilla's
     * {@code isWithinBlockInteractionRange(pos, buffer)} in the body's frame
     * units, so a 1/8 body keeps a 1/8 chest open up to (range + buffer)
     * 1/8-blocks away. Null for blocks of the world (vanilla decides).
     */
    public static @Nullable Boolean menuInRange(net.minecraft.world.entity.player.Player p, net.minecraft.world.level.Level level, BlockPos pos, double buffer) {
        if (!(level instanceof LatticeLevel l) || p.level() instanceof LatticeLevel) return null;
        double s = l.scale();
        double x = l.toAbsX(pos.getX()) * s, y = (pos.getY() + l.geometry().yOffset()) * s, z = l.toAbsZ(pos.getZ()) * s;
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(x, y, z, x + s, y + s, z + s);
        Double test = Bodies.testSize(p);
        double size = Bodies.size(p);
        double range = test == null ? p.blockInteractionRange() + buffer * size : (p.blockInteractionRange() + buffer) * test;
        return box.distanceToSqr(p.getEyePosition()) < range * range;
    }

    // ------------------------------------------------------------------ held-down mining (packets)

    private static final java.util.WeakHashMap<ServerPlayer, Mining> MINING = new java.util.WeakHashMap<>();

    /** A held-down mining action: what is being mined, how far it is, the crack stage shown. */
    private static final class Mining {
        final LatticeBlockHitResult hit;
        float done;
        int stage = -1;
        /** The cell the crack is shown on (the piece of a chip, D243), once shown. */
        @Nullable Cell cracked;

        Mining(LatticeBlockHitResult hit, float done) {
            this.hit = hit;
            this.done = done;
        }
    }

    /**
     * Start mining (left click down). The loader's attack event first; then
     * the block breaks at once when one tick suffices (or in creative), else
     * the server advances the action every tick ({@link #tickMining}) until
     * it is done, aborted or out of reach (D123).
     */
    public static void startMining(ServerPlayer p, LatticeBlockHitResult hit) {
        abortMining(p);
        if (!inReach(p, hit.getLocation())) return;
        ServerLevel world = world(p);
        if (!HandEvents.get().allowAttack(p, world, worldPos(hit), hit.getDirection())) return;
        LatticeWorld w = LatticeWorld.of(world);
        float per = p.isCreative() ? 1.0F : progress(p, target(p, w, hit.cell(), hit.getLocation(), hit.getDirection()));
        if (per >= 1.0F) {
            breakBlock(p, hit);
            return;
        }
        if (per <= 0.0F) return;
        Mining m = new Mining(hit, per);
        MINING.put(p, m);
        show(p, m);
    }

    /**
     * One server tick of a held-down mining action (ServerPlayer.tick): the
     * progress of this tick is vanilla's for the tool held now, the crack
     * overlay follows, and at 1 the block breaks. Returns the progress so
     * far, or null when the player mines nothing.
     */
    public static @Nullable Float tickMining(ServerPlayer p) {
        Mining m = MINING.get(p);
        if (m == null) return null;
        if (p.isRemoved() || !p.isAlive() || !inReach(p, m.hit.getLocation())) {
            abortMining(p);
            return null;
        }
        LatticeWorld w = LatticeWorld.of(world(p));
        float per = progress(p, target(p, w, m.hit.cell(), m.hit.getLocation(), m.hit.getDirection()));
        if (per <= 0.0F) {
            abortMining(p);
            return null;
        }
        m.done += per;
        if (m.done >= 1.0F) {
            abortMining(p);
            breakBlock(p, m.hit);
            return 1.0F;
        }
        show(p, m);
        return m.done;
    }

    /** Stop mining early (a client that predicts): breaks when vanilla's threshold is reached. */
    public static boolean stopMining(ServerPlayer p, LatticeBlockHitResult hit) {
        Mining m = MINING.get(p);
        abortMining(p);
        if (m == null || !m.hit.cell().equals(hit.cell()) || !inReach(p, hit.getLocation())) return false;
        if (m.done < BROKEN) return false;
        return breakBlock(p, hit);
    }

    public static void abortMining(ServerPlayer p, LatticeBlockHitResult hit) {
        abortMining(p);
    }

    /** Ends the player's mining action, if any, and takes its crack overlay away. */
    public static void abortMining(ServerPlayer p) {
        Mining m = MINING.remove(p);
        if (m != null && m.stage >= 0 && m.cracked != null) crumble(p, m.cracked, -1);
    }

    private static void show(ServerPlayer p, Mining m) {
        int stage = Math.min(9, (int) (m.done * 10.0F));
        if (stage == m.stage) return;
        m.stage = stage;
        // A chip cracks the piece it takes, not the whole coarser block (D243): the piece's cell in its own
        // lattice level, where the client draws the coarse block's model at the piece's size.
        Cell cell = m.hit.cell();
        Target t = target(p, LatticeWorld.of(world(p)), cell, m.hit.getLocation(), m.hit.getDirection());
        if (t.mode() == Mode.CHIP && LatticeWorld.of(world(p)).at(t.cell()) != null) cell = t.cell();
        if (m.cracked != null && !m.cracked.equals(cell)) crumble(p, m.cracked, -1);
        m.cracked = cell;
        crumble(p, cell, stage);
    }

    /**
     * The crack overlay on the hit block, in its lattice (P1 sends lattice
     * levels' to every viewer). On a block of the world the breaker id is
     * the complement of the player's id: vanilla doesn't send a player its
     * own id's progress (its client draws that itself), and here the server
     * drives the action.
     */
    public static void crumble(ServerPlayer p, LatticeBlockHitResult hit, int stage) {
        crumble(p, hit.cell(), stage);
    }

    static void crumble(ServerPlayer p, Cell cell, int stage) {
        LatticeWorld.At at = LatticeWorld.of(world(p)).at(cell);
        if (at != null) at.level().destroyBlockProgress(at.level() instanceof LatticeLevel ? p.getId() : ~p.getId(), at.pos(), stage);
    }

    /** How far the player's held-down mining action is, or null. */
    public static @Nullable Float miningProgress(ServerPlayer p) {
        Mining m = MINING.get(p);
        return m == null ? null : m.done;
    }
}
