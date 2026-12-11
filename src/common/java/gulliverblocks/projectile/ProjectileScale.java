package gulliverblocks.projectile;

import gulliverblocks.api.Bodies;
import gulliverblocks.api.ItemScale;
import gulliverblocks.frame.Matter;
import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.item.HandlingLaw;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.matter.Exporter;
import gulliverblocks.platform.Services;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Projectiles carry their scale (round 6, D345-D349; DESIGN.md 8.4, 10.2 "its own scale = the ammo's scale").
 *
 * <p>A projectile is born at the scale of the item it is made from: the ammo of a bow or crossbow, the thrown
 * item, the trident, the rod (D345). It becomes matter of that lattice, exactly like a projectile exported from a
 * lattice level (P5's home tag, D110): it flies in that lattice's Scale Frame (arc, drag, water, the blocks it
 * sticks in, D140), its dimensions are the lattice's, and every launch speed is vanilla's in its own frame (the
 * shot's power times 2^k in world units). A mob's projectile is made at its weapon's scale (the ammo window, as
 * for players); a mob without a weapon (blaze, ghast, snow golem, witch, breeze, llama) shoots at its own body's
 * lattice.
 *
 * <p>Damage (D347): vanilla's number for the flight in the projectile's own frame (an arrow's speed in its own
 * units), times Gulliver's size rule with the projectile's size in the attacker's place: sqrt(projectile size /
 * target size), within 1/8..8. With Gulliver installed and a living shooter Gulliver already applies
 * sqrt(shooter / target); the correction sqrt(projectile / shooter) makes it the projectile's, so nothing is
 * scaled twice. A projectile without a scale of its own keeps Gulliver's rule unchanged.
 */
public final class ProjectileScale {
    private ProjectileScale() {}

    /** Projectiles whose scale was decided where they were made (Projectile.spawnProjectile): the add hook leaves them. */
    private static final Set<Entity> DECIDED = Collections.newSetFromMap(new WeakHashMap<>());

    /** Self-test: what the last projectile damage factor was (target, factor), or null. */
    public static java.util.function.@org.jspecify.annotations.Nullable BiConsumer<LivingEntity, Float> damageProbe;

    /** The lattice a projectile (or any non-living body) is matter of: its home tag; 0 for normal ones. */
    public static int lattice(Entity e) {
        return e instanceof LivingEntity ? 0 : Matter.lattice(e);
    }

    /** Edge length of lattice k (2^k). */
    public static double size(int k) {
        return Math.scalb(1.0D, k);
    }

    // ------------------------------------------------------------------ birth (D345)

    /**
     * Projectile.spawnProjectile, before the shot: the projectile takes the item's scale. A mob without a weapon
     * shoots at its body's lattice. Projectiles made in a lattice level get theirs when they are exported.
     */
    public static void born(Projectile p, ItemStack item) {
        DECIDED.add(p);
        if (!(p.level() instanceof ServerLevel level) || level instanceof LatticeLevel || Exporter.home(p) != 0) return;
        int k = ItemScale.of(item);
        if (k == 0 && p.getOwner() instanceof Mob mob && !armed(mob)) k = bodyLattice(mob);
        bear(level, p, k);
    }

    /**
     * ServerLevel.addFreshEntity of a fresh projectile that didn't pass {@link #born}: a mob's fireball, wither
     * skull, wind charge or spit, made at the mob's body lattice (its speed was set in world units: scaled here).
     */
    public static void added(ServerLevel level, Entity e) {
        if (!(e instanceof Projectile p) || level instanceof LatticeLevel) return;
        if (DECIDED.remove(p) || p.tickCount > 0 || p instanceof ShulkerBullet || Exporter.home(p) != 0) return;
        if (p.getOwner() instanceof Mob mob) bear(level, p, bodyLattice(mob));
    }

    /** Makes a fresh world projectile matter of lattice k: home tag, the speed it has so far x 2^k, dimensions. */
    static void bear(ServerLevel level, Projectile p, int k) {
        if (k == 0) return;
        LatticeWorld w = LatticeWorld.of(level);
        k = Mth.clamp(k, w.minLattice(), w.maxLattice());
        if (k == 0) return;
        p.addTag(Exporter.HOME + k);
        p.setDeltaMovement(p.getDeltaMovement().scale(size(k)));
        p.refreshDimensions();
    }

    /** A mob holding a launcher or a trident shoots its weapon's ammo (D345). */
    private static boolean armed(Mob mob) {
        return mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem || mob.getOffhandItem().getItem() instanceof ProjectileWeaponItem
                || mob.getMainHandItem().getItem() instanceof TridentItem || mob.getOffhandItem().getItem() instanceof TridentItem;
    }

    /** The lattice of a body's size (round(log2 size)); 0 for normal bodies. */
    public static int bodyLattice(Entity body) {
        double s = Bodies.size(body);
        return s == 1.0D || !(s > 0.0D) ? 0 : (int) Math.round(Math.log(s) / Math.log(2.0D));
    }

    /**
     * {@code Projectile.shoot}'s power for a projectile that carries a scale and is shot in the world: vanilla's
     * launch speed in its own frame. Inside a frame or a lattice level the units are already the frame's.
     */
    public static float shotPower(Projectile p, float pow) {
        int k = lattice(p);
        if (k == 0 || !(p.level() instanceof ServerLevel) || p.level() instanceof LatticeLevel || ScaleFrame.activeFrame(p) != null) return pow;
        return pow * (float) size(k);
    }

    /** What a framed-off projectile's own frame speed is, from its world velocity (the arrow's damage, D347). */
    public static Vec3 frameVelocity(Entity p, Vec3 world) {
        int k = lattice(p);
        if (k == 0 || ScaleFrame.activeFrame(p) != null || !(p.level() instanceof ServerLevel)) return world;
        return world.scale(size(-k));
    }

    // ------------------------------------------------------------------ ammo of mobs (D345)

    /**
     * {@code Monster.getProjectile}: a mob's ammo is within one lattice of its weapon, like a player's (D157); the
     * arrow a mob makes up for itself (vanilla's default) is at its weapon's scale.
     */
    public static ItemStack mobAmmo(LivingEntity mob, ItemStack weapon, ItemStack found) {
        if (found.isEmpty() || !(weapon.getItem() instanceof ProjectileWeaponItem)) return found;
        int kw = ItemScale.of(weapon);
        boolean held = found == mob.getMainHandItem() || found == mob.getOffhandItem();
        if (held) return HandlingLaw.ammoFits(ItemScale.of(found), kw) ? found : ItemScale.with(new ItemStack(Items.ARROW), kw);
        return ItemScale.of(found) == kw ? found : ItemScale.with(found, kw);
    }

    // ------------------------------------------------------------------ damage (D347)

    private static Boolean gulliver;

    private static boolean gulliver() {
        if (gulliver == null) gulliver = Services.platform().isModLoaded("gulliver");
        return gulliver;
    }

    /**
     * The factor on damage a scaled projectile deals (D347): Gulliver's size rule with the projectile in the
     * attacker's place. 1 for projectiles without a scale, for damage taken inside a frame (it is applied again
     * after the frame) and for explosions, whose power already carries the size (8.5, D142); a firework's burst
     * keeps vanilla's damage within its scaled radius, so it is scaled here too.
     */
    public static float damageFactor(LivingEntity target, DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (!(direct instanceof Projectile p)) return 1.0F;
        int k = lattice(p);
        if (k == 0 || ScaleFrame.activeFrame(target) != null) return 1.0F;
        if (source.is(DamageTypeTags.IS_EXPLOSION) && !(p instanceof FireworkRocketEntity)) return 1.0F;
        double sp = size(k);
        Entity owner = source.getEntity();
        double f;
        // Gulliver scales by its shooter's size already (MixinLivingEntityDamage): turn the shooter into the projectile
        if (gulliver() && owner instanceof LivingEntity o && o != target) f = Math.sqrt(sp / Math.max(1.0E-6D, Bodies.external(o)));
        else f = Mth.clamp(Math.sqrt(sp / Math.max(1.0E-6D, Bodies.size(target))), 0.125D, 8.0D);
        if (damageProbe != null) damageProbe.accept(target, (float) f);
        return (float) f;
    }

    // ------------------------------------------------------------------ knockback, pearls, loyalty (round 7, D378)

    /**
     * The factor on the knockback a scaled projectile gives (D378): Gulliver's knockback rule with the projectile in the
     * attacker's place, clamp(projectile size / target size, 1/8, 8). Where Gulliver already applied its rule for a
     * living shooter (the hurt knockback), only the correction from the shooter to the
     * projectile. 1 for projectiles without a scale and inside a frame.
     */
    public static double knockbackFactor(LivingEntity target, DamageSource source) {
        if (source == null || !(source.getDirectEntity() instanceof Projectile p)) return 1.0D;
        double want = knockbackFactor(target, p);
        if (want == 1.0D || !gulliver() || !(source.getEntity() instanceof LivingEntity o) || o == target) return want;
        double st = Math.max(1.0E-6D, Bodies.size(target));
        return want / Mth.clamp(Bodies.external(o) / st, 0.125D, 8.0D);
    }

    /** The same rule for a push Gulliver doesn't scale (an arrow's Punch): clamp(projectile size / target size, 1/8, 8). */
    public static double knockbackFactor(LivingEntity target, Projectile p) {
        int k = lattice(p);
        if (k == 0 || ScaleFrame.activeFrame(target) != null) return 1.0D;
        return Mth.clamp(size(k) / Math.max(1.0E-6D, Bodies.size(target)), 0.125D, 8.0D);
    }

    /** A scaled pearl's endermite is of the pearl's lattice (D378). */
    public static void pearlBody(Projectile pearl, Entity made) {
        int k = lattice(pearl);
        if (k == 0 || !(made instanceof LivingEntity body) || !(pearl.level() instanceof ServerLevel level)) return;
        LatticeWorld w = LatticeWorld.of(level);
        Exporter.bodyOfLattice(body, Mth.clamp(k, w.minLattice(), w.maxLattice()));
    }

    /**
     * A scaled pearl's teleport damage (D378): vanilla's 5 for a pearl of the owner's size, sqrt(pearl / owner) for a
     * smaller pearl (D347's law), never more than vanilla for a bigger one (a tiny's falls count world distance, D47).
     */
    public static float pearlDamage(Projectile pearl, Entity owner, float damage) {
        int k = lattice(pearl);
        if (k == 0) return damage;
        return (float) (damage * Math.min(1.0D, Math.sqrt(size(k) / Math.max(1.0E-6D, Bodies.size(owner)))));
    }

    /** A loyal trident's pull home, set in world units before its framed flight: vanilla's in its own frame (D378). */
    public static double loyaltyPull(Entity trident, double vanilla) {
        int k = lattice(trident);
        return k == 0 ? vanilla : vanilla * size(k);
    }

    // ------------------------------------------------------------------ clouds of lingering potions (D346)

    /** Entity tag prefix of a scaled lingering potion's cloud (not a home tag: the cloud's radius carries its size). */
    public static final String CLOUD = "gulliver_blocks.cloud.";

    /** The lattice of the potion that left this cloud, 0 for normal clouds. */
    public static int cloudLattice(Entity cloud) {
        if (cloud.entityTags().isEmpty()) return 0;
        for (String t : cloud.entityTags()) {
            if (!t.startsWith(CLOUD)) continue;
            try {
                return Integer.parseInt(t.substring(CLOUD.length()));
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ fishing (D348)

    /** The square of a hook's line length: vanilla's 32 blocks in the hook's own units. */
    public static double lineSq(Entity hook, double vanilla) {
        int k = lattice(hook);
        return k == 0 ? vanilla : vanilla * size(2 * k);
    }

    /** A catch's speed towards the angler: vanilla's formula in the hook's units (the lift grows with sqrt(distance)). */
    public static Vec3 catchVelocity(Entity hook, double xa, double ya, double za) {
        int k = lattice(hook);
        double d = Math.sqrt(xa * xa + ya * ya + za * za);
        if (k == 0) return new Vec3(xa * 0.1D, ya * 0.1D + Math.sqrt(d) * 0.08D, za * 0.1D);
        double s = size(k);
        return new Vec3(xa * 0.1D, ya * 0.1D + Math.sqrt(d / s) * 0.08D * s, za * 0.1D);
    }

    /** XP is volume (D72): an orb's value from a hook of lattice k, x 2^(3k), rounded stochastically. */
    public static int xp(Entity hook, int value) {
        int k = lattice(hook);
        if (k == 0 || value <= 0) return value;
        double v = Math.scalb((double) value, 3 * k);
        int whole = (int) Math.min(Integer.MAX_VALUE, Math.floor(v));
        return whole + (hook.level().getRandom().nextDouble() < v - whole ? 1 : 0);
    }
}
