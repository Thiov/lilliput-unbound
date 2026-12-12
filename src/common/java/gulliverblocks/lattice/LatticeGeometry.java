package gulliverblocks.lattice;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.dimension.DimensionType;
import org.jspecify.annotations.Nullable;

/**
 * Vertical layout of one lattice level (DESIGN.md 5.1 and 20, D16).
 *
 * Lattice coordinates are a pure scale of the world's: cell (x, y, z) of
 * lattice k covers world [x * 2^k, (x + 1) * 2^k). Horizontally the level
 * uses them unchanged. Vertically a level can only hold y in
 * [-2032, 2032), and the Overworld at 1/8 spans [-512, 2560), so a level
 * may store its cells shifted down by {@link #yOffset}: level y = absolute
 * y - yOffset. The offset is 0 whenever the pure range fits, and is saved
 * with the level, so it never changes for existing data.
 *
 * @param minY          lowest level y (multiple of 16)
 * @param height        level height (multiple of 16)
 * @param logicalHeight the parent's logical height in lattice units
 * @param yOffset       absolute lattice y of level y 0
 */
public record LatticeGeometry(int lattice, int minY, int height, int logicalHeight, int yOffset) {
    public static @Nullable LatticeGeometry compute(DimensionType parent, int k) {
        if (k == 0) return null;
        int pMin = parent.minY();
        int pMax = pMin + parent.height();
        if (k < 0) {
            int f = 1 << -k;
            long absMin = (long) pMin * f;
            long absMax = (long) pMax * f;
            long height = absMax - absMin;
            if (height > DimensionType.Y_SIZE) return null; // needs paged lattices (DESIGN.md 5.3)
            int logical = (int) Math.min(height, (long) parent.logicalHeight() * f);
            if (absMin >= DimensionType.MIN_Y && absMax <= DimensionType.MAX_Y + 1) {
                return new LatticeGeometry(k, (int) absMin, (int) height, logical, 0);
            }
            int levelMin = -((int) (height / 2) & ~15);
            return new LatticeGeometry(k, levelMin, (int) height, logical, (int) absMin - levelMin);
        }
        int f = 1 << k;
        int lo = Math.floorDiv(Math.floorDiv(pMin, f), 16) * 16;
        int hi = Math.floorDiv(-Math.floorDiv(-pMax, f) + 15, 16) * 16;
        int logical = Math.min(hi - lo, -Math.floorDiv(-parent.logicalHeight(), f));
        return new LatticeGeometry(k, lo, hi - lo, logical, 0);
    }

    /** The vertical pages of fine lattice k, or null when it fits one level (DESIGN.md 5.3). */
    public static @Nullable LatticePages pages(DimensionType parent, int k) {
        return LatticePages.of(parent.minY(), parent.height(), k);
    }

    /**
     * The layout of page n of a paged lattice: the page's own range and both
     * bands, stored around level y 0 (LatticePages). holdsAbsY is then true
     * for band rows too; ownership is {@link LatticePages#owns}.
     */
    public static LatticeGeometry forPage(DimensionType parent, LatticePages pages, int n) {
        int f = 1 << -pages.lattice();
        int logicalTop = pages.absMin() + (int) Math.min((long) pages.absMax() - pages.absMin(), (long) parent.logicalHeight() * f);
        return new LatticeGeometry(pages.lattice(), pages.levelMinY(), pages.levelHeight(),
                pages.logicalHeight(n, logicalTop), pages.yOffset(n));
    }

    public int toLevelY(int absY) {
        return absY - yOffset;
    }

    public int toAbsY(int levelY) {
        return levelY + yOffset;
    }

    /** Whether an absolute lattice y can be stored in this level. */
    public boolean holdsAbsY(int absY) {
        int y = absY - yOffset;
        return y >= minY && y < minY + height;
    }

    /** The level's dimension type: the parent's, with this height and no dragon fight. */
    public DimensionType dimensionType(DimensionType parent) {
        //#if MC >= 26.1
        return new DimensionType(parent.hasFixedTime(), parent.hasSkyLight(), parent.hasCeiling(), false,
                1.0D, minY, height, logicalHeight, parent.infiniburn(), parent.ambientLight(),
                parent.monsterSettings(), parent.skybox(), parent.cardinalLightType(), parent.attributes(),
                parent.timelines(), parent.defaultClock());
        //#elif MC >= 1.21.11
        //$$ return new DimensionType(parent.hasFixedTime(), parent.hasSkyLight(), parent.hasCeiling(),
        //$$         1.0D, minY, height, logicalHeight, parent.infiniburn(), parent.ambientLight(),
        //$$         parent.monsterSettings(), parent.skybox(), parent.cardinalLightType(), parent.attributes(),
        //$$         parent.timelines());
        //#elif MC >= 1.21.2
        //$$ // 1.21.10: the type still carries its own time, weather and respawn flags (no environment attributes yet)
        //$$ return new DimensionType(parent.fixedTime(), parent.hasSkyLight(), parent.hasCeiling(), parent.ultraWarm(), parent.natural(),
        //$$         1.0D, parent.bedWorks(), parent.respawnAnchorWorks(), minY, height, logicalHeight, parent.infiniburn(),
        //$$         parent.effectsLocation(), parent.ambientLight(), parent.cloudHeight(), parent.monsterSettings());
        //#else
        //$$ // 1.21.1: no cloud height in the type
        //$$ return new DimensionType(parent.fixedTime(), parent.hasSkyLight(), parent.hasCeiling(), parent.ultraWarm(), parent.natural(),
        //$$         1.0D, parent.bedWorks(), parent.respawnAnchorWorks(), minY, height, logicalHeight, parent.infiniburn(),
        //$$         parent.effectsLocation(), parent.ambientLight(), parent.monsterSettings());
        //#endif
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("lattice", lattice);
        tag.putInt("min_y", minY);
        tag.putInt("height", height);
        tag.putInt("logical_height", logicalHeight);
        tag.putInt("y_offset", yOffset);
        return tag;
    }

    public static LatticeGeometry load(CompoundTag tag) {
        return new LatticeGeometry(tag.getIntOr("lattice", 0), tag.getIntOr("min_y", 0), tag.getIntOr("height", 16),
                tag.getIntOr("logical_height", 16), tag.getIntOr("y_offset", 0));
    }
}
