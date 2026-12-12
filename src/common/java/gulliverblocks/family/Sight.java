package gulliverblocks.family;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.EntityWindow;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Blocks of a lattice that look for bodies (D352, D353; DESIGN.md 7.3, 13): a beacon's or conduit's players, a
 * conduit's target, a bell's listeners and raiders, a hopper's items, a dispenser's sheep and armor stands. A lattice
 * level holds no entities and its Entity Window is empty while no body is framed there, so these found nothing. While
 * such a block looks (a scope opened around vanilla's own query), the window answers with the world's bodies at the
 * mapped box, filtered by a size rule, and vanilla's own distance checks see their positions in the block's lattice
 * units ({@link #position}). Ranges are therefore the block's own, in its blocks: a 1/8 beacon of level 1 reaches 20
 * 1/8-blocks (2.5 world blocks).
 *
 * Size rules: fields (beacon and conduit effects, a conduit's attack, a bell's alarm) reach bodies of every size; a
 * hopper takes item entities of exactly its own scale (12.3); a dispenser handles bodies within the use window of
 * 12.2 (1/8 &lt;= block size / body size &lt;= 8), armor only bodies it fits (D313).
 *
 * Server thread only: a scope is opened only for a {@link LatticeLevel}.
 */
public final class Sight {
    private record Scope(LatticeLevel level, Predicate<Entity> rule) {
    }

    private static final ArrayDeque<Scope> SCOPES = new ArrayDeque<>();

    /** Self-test: bodies outside the world's entity sections (connectionless players) that sight also finds. */
    public static final List<Entity> testBodies = new ArrayList<>();

    private Sight() {}

    /** Every body. */
    public static final Predicate<Entity> ANY = e -> true;

    /** Item entities of exactly lattice k's scale (12.3: a container holds items of its own scale). */
    public static Predicate<Entity> items(int k) {
        return e -> e instanceof ItemEntity i && ItemScale.of(i.getItem()) == k;
    }

    /** Bodies within 12.2's use window of a block of lattice k: 1/8 &lt;= 2^k / size &lt;= 8. */
    public static Predicate<Entity> handled(int k) {
        return e -> {
            double q = Math.scalb(1.0D, k) / Math.max(1e-9, Bodies.size(e));
            return q >= 0.125D - 1e-9 && q <= 8.0D + 1e-9;
        };
    }

    /** Opens a scope for a block of {@code level} looking for bodies; nothing for levels that aren't lattices. */
    public static void open(@Nullable Level level, Predicate<Entity> rule) {
        if (level instanceof LatticeLevel l) SCOPES.push(new Scope(l, rule));
    }

    /** Closes the scope {@link #open} opened for {@code level} (pass the same level). */
    public static void close(@Nullable Level level) {
        if (level instanceof LatticeLevel && !SCOPES.isEmpty()) SCOPES.pop();
    }

    /** The rule of the innermost scope when it is this level's, else null (the Entity Window works as before). */
    public static @Nullable Predicate<Entity> rule(LatticeLevel l) {
        Scope s = SCOPES.peek();
        return s != null && s.level() == l ? s.rule() : null;
    }

    /** The lattice level whose block looks right now, or null. */
    public static @Nullable LatticeLevel looking() {
        Scope s = SCOPES.peek();
        return s == null ? null : s.level();
    }

    /** A body's position as the looking block measures it: in its lattice's units (as is outside any scope). */
    public static Vec3 position(Entity e) {
        LatticeLevel l = looking();
        if (l == null || e.level() == l || ScaleFrame.activeFrame(e) != null) return e.position();
        return ScaleFrame.toFrame(l, e.position());
    }

    /** {@link #position} as a block position. */
    public static BlockPos blockPosition(Entity e) {
        LatticeLevel l = looking();
        if (l == null || e.level() == l || ScaleFrame.activeFrame(e) != null) return e.blockPosition();
        return BlockPos.containing(position(e));
    }

    /** A hopper of {@code level} sucking item entities: those of its own scale (12.3). */
    public static void openItems(@Nullable Level level) {
        if (level instanceof LatticeLevel l) open(l, items(l.lattice()));
    }

    // ------------------------------------------------------------------ dispensers (D353)

    /**
     * vanilla's {@code EquipmentDispenseItemBehavior.dispenseEquipment} for a dispenser of a lattice: the piece is
     * matter of the dispenser's lattice (stamped), goes only onto a world body in the cell in front that it fits (D313,
     * via vanilla's own {@code canEquipWithDispenser}) and that is within the use window.
     */
    public static boolean equip(LatticeLevel l, net.minecraft.core.dispenser.BlockSource source, net.minecraft.world.item.ItemStack dispensed) {
        BlockPos pos = source.pos().relative(source.state().getValue(net.minecraft.world.level.block.DispenserBlock.FACING));
        net.minecraft.world.item.ItemStack stamped = gulliverblocks.item.Boundary.out(l.lattice(), dispensed.copyWithCount(1));
        Predicate<Entity> rule = handled(l.lattice());
        //#if MC >= 1.21.2
        List<Entity> found = entities(l, rule, null, new AABB(pos),
                e -> e instanceof net.minecraft.world.entity.LivingEntity le && le.canEquipWithDispenser(stamped));
        //#else
        //$$ // vanilla's armor dispensing before 1.21.2: a mob that can wear it
        //$$ List<Entity> found = entities(l, rule, null, new AABB(pos), new net.minecraft.world.entity.EntitySelector.MobCanWearArmorEntitySelector(stamped));
        //#endif
        if (found.isEmpty()) return false;
        net.minecraft.world.entity.LivingEntity target = (net.minecraft.world.entity.LivingEntity) found.getFirst();
        net.minecraft.world.entity.EquipmentSlot slot = target.getEquipmentSlotForItem(stamped);
        dispensed.shrink(1);
        target.setItemSlot(slot, stamped);
        if (target instanceof net.minecraft.world.entity.Mob mob) {
            //#if MC >= 1.21.2
            mob.setGuaranteedDrop(slot);
            //#else
            //$$ mob.setDropChance(slot, 2.0F);
            //#endif
            mob.setPersistenceRequired();
        }
        return true;
    }

    /**
     * Vanilla's {@code ShearsDispenseItemBehavior.tryShearEntity} for a dispenser of a lattice: a world body in the cell
     * in front, within the use window, is sheared in its own world (its wool comes out at its own scale).
     */
    public static boolean shear(LatticeLevel l, BlockPos pos, net.minecraft.world.item.ItemStack tool) {
        for (Entity e : entities(l, handled(l.lattice()), null, new AABB(pos), net.minecraft.world.entity.EntitySelector.NO_SPECTATORS)) {
            //#if MC >= 1.21.2
            if (e.shearOffAllLeashConnections(null)) return true;
            if (e instanceof net.minecraft.world.entity.Shearable s && s.readyForShearing() && e.level() instanceof net.minecraft.server.level.ServerLevel w) {
                s.shear(w, net.minecraft.sounds.SoundSource.BLOCKS, tool);
            //#else
            //$$ // (shears cut no leashes before 1.21.6)
            //$$ if (e instanceof net.minecraft.world.entity.Shearable s && s.readyForShearing() && e.level() instanceof net.minecraft.server.level.ServerLevel w) {
            //$$     s.shear(net.minecraft.sounds.SoundSource.BLOCKS);
            //#endif
                l.gameEvent(null, net.minecraft.world.level.gameevent.GameEvent.SHEAR, pos);
                return true;
            }
        }
        return false;
    }

    /** The Entity Window's answer inside a scope: the world's bodies in the mapped box that pass the rule. */
    public static List<Entity> entities(LatticeLevel l, Predicate<Entity> rule, @Nullable Entity except, AABB box, Predicate<? super Entity> selector) {
        AABB world = EntityWindow.toWorld(l, box);
        List<Entity> out = new ArrayList<>(l.parent().getEntities(except, world, e -> rule.test(e) && selector.test(e)));
        for (Entity e : testBodies) {
            if (e != except && !out.contains(e) && e.getBoundingBox().intersects(world) && rule.test(e) && selector.test(e)) out.add(e);
        }
        return out;
    }

    public static <T extends Entity> void entities(LatticeLevel l, Predicate<Entity> rule, EntityTypeTest<Entity, T> type, AABB box,
                                                   Predicate<? super T> selector, List<? super T> output, int maxResults) {
        AABB world = EntityWindow.toWorld(l, box);
        l.parent().getEntities(type, world, e -> rule.test(e) && selector.test(e), output, maxResults);
        for (Entity e : testBodies) {
            if (output.size() >= maxResults) return;
            T t = type.tryCast(e);
            if (t != null && !output.contains(t) && e.getBoundingBox().intersects(world) && rule.test(e) && selector.test(t)) output.add(t);
        }
    }
}
