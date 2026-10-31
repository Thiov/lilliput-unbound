package gulliverblocks.lattice;

import org.jspecify.annotations.Nullable;

/**
 * Vertical pages of a fine lattice that is taller than one level (DESIGN.md
 * 5.3, D35; docs/status/P8-pages.md, D100–D104). Pure arithmetic with no
 * Minecraft types, so it is unit-tested.
 *
 * A fine lattice spans absolute lattice y [absMin, absMax) (the parent's range
 * times 2^|k|). When that is taller than a level can hold with two bands, it
 * is cut into {@link #count} pages of {@link #height} absolute blocks, counted
 * from absMin: page n owns absolute y [absMin + n·height, absMin + (n+1)·height),
 * the last page ending at absMax. Level y = absolute y − absMin − n·height −
 * height/2, so a page's own cells are level y in [−height/2, height/2) on
 * every page, and its two 16-block bands (one chunk section each) lie just
 * outside: below, inert copies of the lower page's top rows; above, of the
 * upper page's bottom rows. height is a multiple of 32, so both bands are
 * whole sections and "is this a band" is a section test, like the tile bands
 * of D34 are a chunk test.
 */
public record LatticePages(int lattice, int absMin, int absMax, int count, int height) {
    /** Level limits (DimensionType.MIN_Y, Y_SIZE): y in [−2032, 2032). */
    public static final int LEVEL_MIN_Y = -2032;
    public static final int LEVEL_HEIGHT = 4064;
    /** Band height above and below a page. */
    public static final int BAND = 16;
    /** Tallest page: a level less its two bands. */
    public static final int MAX_PAGE = LEVEL_HEIGHT - 2 * BAND;

    /**
     * The pages of fine lattice k (k &lt; 0) of a parent dimension, or null when
     * the lattice fits one level and needs none ({@link LatticeGeometry}'s D16
     * layout then applies unchanged).
     */
    public static @Nullable LatticePages of(int parentMinY, int parentHeight, int k) {
        if (k >= 0) return null;
        long f = 1L << -k;
        long absMin = parentMinY * f;
        long absMax = (parentMinY + (long) parentHeight) * f;
        long total = absMax - absMin;
        if (total <= LEVEL_HEIGHT) return null;
        int count = (int) ((total + MAX_PAGE - 1) / MAX_PAGE);
        long per = (total + count - 1) / count;
        int height = (int) ((per + 31) & ~31L);
        return new LatticePages(k, (int) absMin, (int) absMax, count, height);
    }

    /** Whether an absolute lattice y belongs to the lattice at all. */
    public boolean holds(int absY) {
        return absY >= absMin && absY < absMax;
    }

    /** The page owning an absolute lattice y (only meaningful when {@link #holds}). */
    public int pageOf(int absY) {
        return Math.floorDiv(absY - absMin, height);
    }

    /** Lowest absolute y page n owns. */
    public int pageMin(int n) {
        return absMin + n * height;
    }

    /** One above the highest absolute y page n owns. */
    public int pageMax(int n) {
        return Math.min(absMax, absMin + (n + 1) * height);
    }

    /** Absolute lattice y of level y 0 on page n (the page's D16 offset). */
    public int yOffset(int n) {
        return absMin + n * height + height / 2;
    }

    public int toLevelY(int n, int absY) {
        return absY - yOffset(n);
    }

    public int toAbsY(int n, int levelY) {
        return levelY + yOffset(n);
    }

    /** Lowest level y of a page level, bottom band included (the same on every page). */
    public int levelMinY() {
        return -height / 2 - BAND;
    }

    /** Height of a page level, both bands included. */
    public int levelHeight() {
        return height + 2 * BAND;
    }

    /** Whether a level y of a page lies in one of its bands. */
    public boolean isBandY(int levelY) {
        return levelY < -height / 2 || levelY >= height / 2;
    }

    /** Whether section y (level y &gt;&gt; 4) of a page level is a band section. */
    public boolean isBandSection(int sectionY) {
        return isBandY(sectionY << 4);
    }

    /** Whether page n's level stores absolute y, as its own cell or as a band copy. */
    public boolean reaches(int n, int absY) {
        return holds(absY) && absY >= pageMin(n) - BAND && absY < pageMax(n) + BAND;
    }

    /** Whether page n owns absolute y. */
    public boolean owns(int n, int absY) {
        return holds(absY) && absY >= pageMin(n) && absY < pageMax(n);
    }

    /**
     * Whether an own cell of page n has a copy in a neighbouring page's band
     * (it lies within 16 blocks of an edge shared with a page): −1 for the
     * page below, +1 for the page above, 0 for none.
     */
    public int nearEdge(int n, int absY) {
        if (n > 0 && absY < pageMin(n) + BAND) return -1;
        if (n < count - 1 && absY >= pageMax(n) - BAND) return 1;
        return 0;
    }

    /**
     * Logical height of page n's level for a parent whose logical top lies at
     * absolute lattice y {@code logicalTop}: the part of the page level below
     * it, at most the level height.
     */
    public int logicalHeight(int n, int logicalTop) {
        int below = logicalTop - toAbsY(n, levelMinY());
        return Math.max(0, Math.min(levelHeight(), below));
    }

    /** Suffix of a page level's id after the tile ({@code .../<k>/<tx>_<tz>/p<n>}). */
    public static String idSuffix(int n) {
        return "/p" + n;
    }

    /**
     * Path of a fine lattice level's id under the mod namespace:
     * {@code lattice/<ns>/<path>/<k>/<tx>_<tz>}, with {@link #idSuffix} only
     * for a page ({@code page >= 0}), so unpaged tiles keep their ids (D102).
     */
    public static String levelPath(String namespace, String path, int k, int tileX, int tileZ, int page) {
        String base = "lattice/" + namespace + "/" + path + "/" + k + "/" + tileX + "_" + tileZ;
        return page < 0 ? base : base + idSuffix(page);
    }
}
