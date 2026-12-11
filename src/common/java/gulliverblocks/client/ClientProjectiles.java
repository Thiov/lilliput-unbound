package gulliverblocks.client;

import gulliverblocks.api.ItemScale;
import gulliverblocks.network.ProjectilePayloads;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.ItemSupplier;

import java.util.UUID;

/**
 * Projectiles of a scale on the client (round 6, D345): the server says which lattice a projectile is matter of
 * when the player starts seeing it ({@link ProjectilePayloads.Scale}); the projectile is drawn at that size, and
 * the particles of its flight and its impact (an arrow's crits, a snowball's puff, an egg's shell) are drawn at
 * that size too. Thrown items (snowballs, eggs, potions, fire charges, fireworks) already draw their item at the
 * item's scale (ScaledItems, D260): the entity is scaled by what the item's own scale leaves over.
 */
public final class ClientProjectiles {
    private ClientProjectiles() {}

    /** What a render state is drawn at (MixinEntityRenderStateR6P). */
    public interface State {
        float gb$r6pScale();

        void gb$r6pSetScale(float scale);
    }

    private record Known(UUID uuid, int lattice) {}

    /** By entity id; the UUID guards against an id reused by another entity. Client thread only. */
    private static final Int2ObjectOpenHashMap<Known> KNOWN = new Int2ObjectOpenHashMap<>();

    static void onScale(ProjectilePayloads.Scale p) {
        if (KNOWN.size() > 4096) prune();
        KNOWN.put(p.entityId(), new Known(p.uuid(), p.lattice()));
    }

    private static void prune() {
        var level = Minecraft.getInstance().level;
        KNOWN.int2ObjectEntrySet().removeIf(e -> level == null || level.getEntity(e.getIntKey()) == null);
    }

    /** The lattice the server said this projectile is matter of, 0 when it said nothing. */
    public static int lattice(Entity e) {
        if (KNOWN.isEmpty()) return 0;
        Known k = KNOWN.get(e.getId());
        return k != null && k.uuid().equals(e.getUUID()) ? k.lattice() : 0;
    }

    /** The lattice whose size a projectile is: its own, else (an eye of ender, a thrown item never stamped as matter) its item's. */
    public static int sizeLattice(Entity e) {
        int k = lattice(e);
        if (k == 0 && e instanceof ItemSupplier s) k = ItemScale.of(s.getItem());
        return k;
    }

    /**
     * What the entity's whole model is scaled by: its size, less what its item is already drawn at (thrown items),
     * and 1 for fishing hooks (only the bobber is scaled, MixinFishingHookRendererR6P; the line runs to the rod).
     */
    public static float renderScale(Entity e) {
        int k = lattice(e);
        if (k == 0 || e instanceof FishingHook) return 1.0F;
        if (e instanceof ItemSupplier s) k -= ItemScale.of(s.getItem());
        return k == 0 ? 1.0F : (float) Math.scalb(1.0D, k);
    }

    /** The size of a fishing hook's bobber. */
    public static float bobberScale(Entity e) {
        int k = lattice(e);
        return k == 0 ? 1.0F : (float) Math.scalb(1.0D, k);
    }

    /** What the particles a projectile makes are drawn at: its size, less what Gulliver's own particle scaling gives it. */
    public static float particleScale(Entity e) {
        int k = sizeLattice(e);
        if (k == 0) return 1.0F;
        float drawn = ScaledItems.drawnSize(e);
        return (float) Math.scalb(1.0D, k) / (drawn > 0.0F ? drawn : 1.0F);
    }

    // ------------------------------------------------------------------ arrows stuck in a body (D406)

    /** By entity id: the lattice of each stuck arrow, in the order vanilla draws them. Client thread only. */
    private static final Int2ObjectOpenHashMap<byte[]> STUCK = new Int2ObjectOpenHashMap<>();

    static void onStuck(ProjectilePayloads.Stuck p) {
        if (p.lattices().length == 0) STUCK.remove(p.entityId());
        else STUCK.put(p.entityId(), p.lattices());
    }

    /** The body's size as Gulliver draws it (1 without Gulliver). */
    private static float bodySize(int entityId) {
        var level = Minecraft.getInstance().level;
        Entity e = level == null ? null : level.getEntity(entityId);
        return e == null ? 1.0F : (float) gulliverblocks.api.Bodies.external(e);
    }

    /** Gulliver's own-size rule for a stuck normal arrow (#35, VisualSize.stuckInBodyScale): 1/size, at most 2. */
    private static double gulliverStuck(double size) {
        return !(size > 0.0D) || size == 1.0D ? 1.0D : Math.min(1.0D / size, 2.0D);
    }

    /** The size of the i-th stuck arrow next to the body (1: a normal arrow in a normal body), Gulliver's cap of 2 kept. */
    public static float stuckProportion(int entityId, int index) {
        double s = bodySize(entityId);
        byte[] l = STUCK.get(entityId);
        int k = l == null || index >= l.length ? 0 : l[index];
        if (k == 0) return (float) gulliverStuck(s);
        double ratio = Math.scalb(1.0D, k) / s;
        return (float) (ratio == 1.0D ? 1.0D : Math.min(ratio, 2.0D));
    }

    /** What the i-th stuck arrow's model is scaled by on top of Gulliver's rule (MixinStuckInBodyLayerR9). */
    public static float stuckFactor(int entityId, int index) {
        byte[] l = STUCK.isEmpty() ? null : STUCK.get(entityId);
        if (l == null || index >= l.length || l[index] == 0) return 1.0F;
        return (float) (stuckProportion(entityId, index) / gulliverStuck(bodySize(entityId)));
    }

    // ------------------------------------------------------------------ particles of a projectile's own work

    private static final float[] STACK = new float[16];
    private static int depth;

    /** Particles made from here until {@link #end} are drawn at this projectile's size (a client tick, an entity event). */
    public static void begin(Entity e) {
        if (depth < STACK.length) STACK[depth] = ClientLatticeLevel.particleScale;
        depth++;
        float s = particleScale(e);
        if (s != 1.0F) ClientLatticeLevel.particleScale = s;
    }

    public static void end() {
        if (depth == 0) return;
        depth--;
        if (depth < STACK.length) ClientLatticeLevel.particleScale = STACK[depth];
    }
}
