package gulliverblocks.matter;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.lattice.EntityExport;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.mixin.EntityAccessor;
import gulliverblocks.mixin.PrimedTntAccessor;
import gulliverblocks.platform.Services;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Entity export (DESIGN.md 8.1): lattice levels hold no entities, so every
 * entity added to one is re-homed into its world at the mapped position,
 * with its velocity x 2^k, its body size x 2^k, items of scale 2^k, XP of
 * value x 2^(3k) and, for anything exported from a lattice other than 0, a
 * {@code home} tag naming that lattice (falling blocks land there, 8.2).
 *
 * Living entities are copied into the world the way a dimension change
 * copies them (their AI and navigation hold the level they were made in);
 * everything else is moved as the same object, so code that keeps changing
 * an entity after adding it (anvils, dripstone) still reaches it.
 */
public final class Exporter implements EntityExport {
    /** Entity tag prefix of the home lattice; the tag is saved with the entity. */
    public static final String HOME = "lilliput_unbound.home.";
    /** XP below one point per world is carried over until it adds up (a 1/8 ore gives 1/512 of its XP). */
    private static final Map<ServerLevel, double[]> XP_CARRY = new WeakHashMap<>();
    private static Method halve, dbl;
    private static boolean looked;

    public static void install() {
        EntityExport.set(new Exporter());
    }

    /** The lattice an entity was exported from (its home, 8.2), 0 for everything else. */
    public static int home(Entity e) {
        for (String t : e.entityTags()) {
            if (t.startsWith(HOME)) {
                try {
                    return Integer.parseInt(t.substring(HOME.length()));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 0;
    }

    /** World position of a position in a lattice level. */
    public static Vec3 toWorld(LatticeLevel l, double x, double y, double z) {
        double s = l.scale();
        return new Vec3((x + l.toAbsX(0)) * s, (y + l.geometry().yOffset()) * s, (z + l.toAbsZ(0)) * s);
    }

    /** Level position (in a lattice level) of a world position. */
    public static Vec3 toLevel(LatticeLevel l, Vec3 world) {
        double s = l.scale();
        return new Vec3(world.x / s - l.toAbsX(0), world.y / s - l.geometry().yOffset(), world.z / s - l.toAbsZ(0));
    }

    /** The world copy of a living body exported from a lattice level, by the original vanilla still holds (D329). */
    private static final java.util.Map<Entity, Entity> EXPORTED = new java.util.WeakHashMap<>();

    /**
     * What a lattice-made living body became in the world, or null: vanilla goes on with the original after
     * adding it (a spawner's {@code spawnAnim} poof), and the original is in no world.
     */
    public static @Nullable Entity exportedAs(Entity original) {
        return EXPORTED.get(original);
    }

    @Override
    public boolean export(LatticeLevel from, Entity entity) {
        ServerLevel world = from.parent();
        if (entity instanceof ExperienceOrb orb) return exportXp(world, from, orb);
        return exportTree(world, from, entity) != null;
    }

    private static @Nullable Entity exportTree(ServerLevel world, LatticeLevel from, Entity e) {
        List<Entity> riders = List.copyOf(e.getPassengers());
        Entity out = rehome(world, from, e);
        if (out == null || !world.addFreshEntity(out)) return null;
        for (Entity p : riders) {
            Entity q = exportTree(world, from, p);
            if (q == null || q.getVehicle() == out) continue;
            if (q.isPassenger()) q.stopRiding();
            q.startRiding(out, true, false);
        }
        return out;
    }

    private static @Nullable Entity rehome(ServerLevel world, LatticeLevel from, Entity e) {
        int k = from.lattice();
        double s = from.scale();
        Vec3 at = toWorld(from, e.getX(), e.getY(), e.getZ());
        Vec3 v = e.getDeltaMovement().scale(s);
        // The body's size inside the lattice, read before it becomes matter of lattice k (the item's stamp, the home
        // tag): a non-living body is the same object on both sides, and its size must be multiplied by 2^k once (D180).
        double sizeInside = Bodies.size(e);
        // a hanging thing keeps the lattice block it hangs on (D342), read before the move below re-anchors it
        net.minecraft.core.BlockPos hangsAt = e instanceof net.minecraft.world.entity.decoration.BlockAttachedEntity a ? a.getPos() : null;
        Entity out;
        if (e instanceof LivingEntity) {
            out = e.getType().create(world, EntitySpawnReason.DIMENSION_TRAVEL);
            if (out == null) return null;
            out.restoreFrom(e);
            EXPORTED.put(e, out);
        } else {
            out = e;
            ((EntityAccessor) out).gb$exportSetLevel(world);
        }
        out.snapTo(at.x, at.y, at.z, e.getYRot(), e.getXRot());
        out.setDeltaMovement(v);
        // round 13 (D516): a hatched turtle's home is a block of the lattice level it came from
        if (out instanceof net.minecraft.world.entity.animal.turtle.Turtle turtle) gulliverblocks.life.Turtles.exported(turtle, from);
        // Items inside a lattice carry no scale (D29): the stack leaving lattice k is stamped k (P6's Boundary.out at merge).
        // ... or with the scale of the body it was made for, when it was too big for it (D247): then the item is
        // matter of that lattice, and its home tag and size are that lattice's too.
        int kb = k;
        if (out instanceof ItemEntity item) {
            kb = Carry.exportLattice(item, k);
            if (kb != k) item.removeTag(Carry.TAG + kb);
            item.setItem(gulliverblocks.item.Boundary.out(kb, item.getItem()));
            // round 12 (D436): it popped at vanilla's speed in the lattice's units; an item smaller than the lattice's
            // blocks (made for a smaller body, D247, or kept smaller in storage, D408) at vanilla's in its own
            int ki = ItemScale.of(item.getItem());
            if (ki < k) item.setDeltaMovement(v.scale(Math.scalb(1.0D, ki - k)));
            DropVelocity.settled(item);
        }
        if (out instanceof PrimedTnt tnt) ((PrimedTntAccessor) tnt).gb$setPower((float) (((PrimedTntAccessor) tnt).gb$power() * s));
        if (kb != 0) {
            out.addTag(HOME + kb);
            resize(out, sizeInside, kb);
            // R6 entities (D342, D343): a hanging thing stays on its lattice block; a vehicle or crystal has its box at once
            if (out instanceof net.minecraft.world.entity.decoration.BlockAttachedEntity a && hangsAt != null) Hanging.exported(a, from, hangsAt);
            else if (EntityItems.drawnAtScale(out)) out.refreshDimensions();
            // R7 entities (D375): what a lattice-made mob holds and carries is matter of its lattice too
            if (out instanceof LivingEntity body) MobGear.stamp(body, kb);
        }
        return out;
    }

    /**
     * A living body made in the world for a thing of lattice k (a scaled pearl's endermite, D378): matter of that
     * lattice like an exported one (home tag, body size x 2^k through Gulliver, or the self-test's size).
     */
    public static void bodyOfLattice(LivingEntity body, int k) {
        if (k == 0) return;
        body.addTag(HOME + k);
        resize(body, Bodies.size(body), k);
    }

    /** XP is volume: value x 2^(3k), fractions carried over per world (D72). */
    private static boolean exportXp(ServerLevel world, LatticeLevel from, ExperienceOrb orb) {
        double[] carry = XP_CARRY.computeIfAbsent(world, w -> new double[1]);
        double v = Math.scalb((double) orb.getValue(), 3 * from.lattice()) + carry[0];
        int whole = (int) Math.min(Integer.MAX_VALUE, Math.floor(v));
        carry[0] = v - whole;
        if (whole > 0) ExperienceOrb.award(world, toWorld(from, orb.getX(), orb.getY(), orb.getZ()), whole);
        return true;
    }

    /** Body size x 2^k: through Gulliver when it is installed; self-tests record it with {@link Bodies#setTestSize} (D71). */
    private static void resize(Entity out, double sizeInside, int k) {
        double size = sizeInside * Math.scalb(1.0D, k);
        Method m = gulliver(k < 0);
        if (m != null && m.getDeclaringClass().isInstance(out)) {
            try {
                for (int i = 0; i < Math.abs(k); i++) m.invoke(out);
                return;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        if (gulliverblocks.debug.SelfTest.ENABLED) Bodies.setTestSize(out, size);
    }

    //#if MC < 1.20.5
    //$$ /** Gives a body the Gulliver size of another (a slime's child: Gulliver passes sizes on in conversions only; D459). */
    //$$ public static void gulliverSizeOf(Entity from, Entity to) {
    //$$     int k = (int) Math.round(Math.log(Bodies.external(from) / Bodies.external(to)) / Math.log(2.0D));
    //$$     Method m = k == 0 ? null : gulliver(k < 0);
    //$$     if (m == null || !m.getDeclaringClass().isInstance(to)) return;
    //$$     try {
    //$$         for (int i = 0; i < Math.abs(k); i++) m.invoke(to);
    //$$     } catch (ReflectiveOperationException ignored) {
    //$$     }
    //$$ }
    //$$
    //#endif
    private static @Nullable Method gulliver(boolean smaller) {
        if (!looked) {
            looked = true;
            if (Services.platform().isModLoaded("gulliver")) {
                try {
                    Class<?> api = Class.forName("gulliver.api.IResizeableEntity");
                    halve = api.getMethod("halveSize");
                    dbl = api.getMethod("doubleSize");
                } catch (ReflectiveOperationException e) {
                    halve = dbl = null;
                }
            }
        }
        return smaller ? halve : dbl;
    }
}
