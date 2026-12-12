package gulliverblocks.matter;

import gulliverblocks.block.LatticeMarkerBlock;
import gulliverblocks.init.GBBlocks;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.lattice.LatticeWorld;
import gulliverblocks.lattice.octree.LatticeOctree.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
//#if MC >= 1.21.2
import net.minecraft.core.particles.ExplosionParticleInfo;
//#else
//$$
//#endif
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
//#if MC >= 1.21.2
import net.minecraft.util.random.WeightedList;
//#else
//$$
//#endif
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Explosions across lattices (DESIGN.md 8.5). An explosion of world power P
 * at world position x is run once more in every other lattice level that
 * has content within its reach, with power P / 2^k at the mapped position,
 * by vanilla (that lattice's blast resistance, rays through its view).
 * Entities are hit once, in world units: lattice levels hold none, and an
 * explosion that starts in a lattice level also runs in the world with the
 * original source.
 *
 * Markers never explode; a ray through one loses what the content it stands
 * for would take (D74): a cover its owner's resistance, a split cell the
 * volume-weighted mean of its children's.
 */
public final class Explosions {
    /** Lattice passes are not themselves spread to other lattices. */
    private static boolean nested;
    /** Below this power a pass destroys nothing (vanilla rays lose 0.225 per step). */
    private static final float MIN_POWER = 0.1F;
    /** A pass is capped where vanilla caps TNT (128): a big blast's 1/8 pass would otherwise march millions of cells (D76). */
    private static final float MAX_POWER = 128.0F;

    private Explosions() {}

    public static boolean inPass() {
        return nested;
    }

    /** After vanilla ran an explosion in {@code level} (world or lattice level). */
    //#if MC >= 1.21.2
    public static void after(ServerLevel level, @Nullable Entity source, @Nullable DamageSource damage, @Nullable ExplosionDamageCalculator calc,
                             double x, double y, double z, float r, boolean fire, Level.ExplosionInteraction interaction,
                             ParticleOptions small, ParticleOptions large, WeightedList<ExplosionParticleInfo> particles, Holder<SoundEvent> sound) {
    //#else
    //$$ // (no block particles before 1.21.9)
    //$$ public static void after(ServerLevel level, @Nullable Entity source, @Nullable DamageSource damage, @Nullable ExplosionDamageCalculator calc,
    //$$                          double x, double y, double z, float r, boolean fire, Level.ExplosionInteraction interaction,
    //$$                          ParticleOptions small, ParticleOptions large, Holder<SoundEvent> sound) {
    //#endif
        if (nested) return;
        LatticeWorld w = LatticeWorld.of(level);
        int origin = level instanceof LatticeLevel l ? l.lattice() : 0;
        if (origin == 0 && !hasLattices(w)) return;
        Vec3 c = level instanceof LatticeLevel l ? Exporter.toWorld(l, x, y, z) : new Vec3(x, y, z);
        double power = r * Math.scalb(1.0D, origin);
        double reach = power * 2.0D + 2.0D;
        nested = true;
        try {
            for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
                if (k == origin) continue;
                float p = (float) Math.min(MAX_POWER, power / Math.scalb(1.0D, k));
                if (p < MIN_POWER) continue;
                if (k == 0) {
                    gulliverblocks.projectile.ScaledEffects.worldPass(origin); // its particles at the origin's size (D379)
                    //#if MC >= 1.21.2
                    w.level().explode(source, damage, calc, c.x, c.y, c.z, p, fire, interaction, small, large, particles, sound);
                    //#else
                    //$$ w.level().explode(source, damage, calc, c.x, c.y, c.z, p, fire, interaction, small, large, sound);
                    //#endif
                    continue;
                }
                for (LatticeLevel l : withContent(w, k, c, reach)) {
                    Vec3 at = Exporter.toLevel(l, c);
                    //#if MC >= 1.21.2
                    l.explode(null, null, null, at.x, at.y, at.z, p, fire, interaction, small, large, particles, sound);
                    //#else
                    //$$ l.explode(null, null, null, at.x, at.y, at.z, p, fire, interaction, small, large, sound);
                    //#endif
                }
            }
        } finally {
            nested = false;
        }
    }

    private static boolean hasLattices(LatticeWorld w) {
        for (int k = w.minLattice(); k <= w.maxLattice(); k++) {
            if (k > 0 && w.lattice(k) != null) return true;
            if (k < 0 && !w.tiles(k).isEmpty()) return true;
        }
        return false;
    }

    /** The levels of lattice k holding data within {@code reach} world blocks of c. */
    static List<LatticeLevel> withContent(LatticeWorld w, int k, Vec3 c, double reach) {
        List<LatticeLevel> out = new ArrayList<>();
        double s = Math.scalb(1.0D, k);
        int x0 = (int) Math.floor((c.x - reach) / s), x1 = (int) Math.floor((c.x + reach) / s);
        int z0 = (int) Math.floor((c.z - reach) / s), z1 = (int) Math.floor((c.z + reach) / s);
        List<LatticeLevel> candidates = new ArrayList<>();
        if (k > 0) {
            LatticeLevel l = w.lattice(k);
            if (l != null) candidates.add(l);
        } else {
            for (int tx = LatticeLevel.tileOf(x0); tx <= LatticeLevel.tileOf(x1); tx++)
                for (int tz = LatticeLevel.tileOf(z0); tz <= LatticeLevel.tileOf(z1); tz++) {
                    LatticeLevel l = w.tile(k, tx, tz);
                    if (l != null) candidates.add(l);
                }
        }
        for (LatticeLevel l : candidates) {
            boolean any = false;
            for (int cx = l.toLocalX(x0) >> 4; cx <= l.toLocalX(x1) >> 4 && !any; cx++)
                for (int cz = l.toLocalZ(z0) >> 4; cz <= l.toLocalZ(z1) >> 4 && !any; cz++)
                    any = l.index().has(cx, cz);
            if (any) out.add(l);
        }
        return out;
    }

    // ------------------------------------------------------------------ markers in a ray

    /** Blast resistance of a marker: what the content it presents would take (D74). */
    public static float markerResistance(BlockGetter getter, BlockPos pos, BlockState marker) {
        if (!(getter instanceof ServerLevel level)) return 0.0F;
        LatticeWorld w = LatticeWorld.of(level);
        Cell c = level instanceof LatticeLevel l
                ? new Cell(l.lattice(), l.toAbsX(pos.getX()), l.geometry().toAbsY(pos.getY()), l.toAbsZ(pos.getZ()))
                : new Cell(0, pos.getX(), pos.getY(), pos.getZ());
        return resistance(w, c, marker, 0);
    }

    private static float resistance(LatticeWorld w, Cell c, BlockState st, int depth) {
        if (st.getBlock() == GBBlocks.COVER) {
            LatticeWorld.At o = w.ownerOf(c);
            return o == null ? 0.0F : plain(o.state());
        }
        if (st.getBlock() == GBBlocks.SPLIT) {
            if (depth > 6 || c.k() - 1 < w.minLattice()) return 0.0F;
            float sum = 0.0F;
            for (int i = 0; i < 8; i++) {
                Cell ch = c.child(i);
                LatticeWorld.At at = w.at(ch);
                if (at == null || at.state().isAir()) continue;
                sum += resistance(w, ch, at.state(), depth + 1);
            }
            return sum / 8.0F;
        }
        return plain(st);
    }

    private static float plain(BlockState st) {
        if (st.isAir()) return 0.0F;
        if (LatticeMarkerBlock.is(st)) return 0.0F;
        return Math.max(st.getBlock().getExplosionResistance(), st.getFluidState().getExplosionResistance());
    }
}
