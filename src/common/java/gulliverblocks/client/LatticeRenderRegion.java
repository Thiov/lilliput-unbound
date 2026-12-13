//#if MC >= 26.2
package gulliverblocks.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The client view a lattice section is meshed against (DESIGN.md 14.2,
 * 14.3): vanilla's render region over the lattice level's 3 x 3 x 3
 * sections (real blocks, the cover shell and split markers for culling and
 * AO), with light composed with the world's at the same spot (D38) and
 * biome tints taken from the world there (grass in a 1/8 garden is the
 * world's grass colour).
 */
public final class LatticeRenderRegion extends RenderSectionRegion {
    private final ClientLatticeLevel lattice;
    private final ClientLevel world;
    private final LatticeTransform t;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

    private LatticeRenderRegion(ClientLatticeLevel lattice, int minX, int minY, int minZ, SectionCopy[] sections) {
        super(lattice, minX, minY, minZ, sections);
        this.lattice = lattice;
        this.world = lattice.parent();
        this.t = lattice.transform();
    }

    public static LatticeRenderRegion create(ClientLatticeLevel level, SectionPos centre) {
        int minX = centre.x() - 1, minY = centre.y() - 1, minZ = centre.z() - 1;
        SectionCopy[] sections = new SectionCopy[27];
        for (int z = minZ; z <= minZ + 2; z++) {
            for (int y = minY; y <= minY + 2; y++) {
                for (int x = minX; x <= minX + 2; x++) {
                    LevelChunk chunk = level.getChunk(x, z);
                    sections[RenderSectionRegion.index(minX, minY, minZ, x, y, z)] = new SectionCopy(chunk, chunk.getSectionIndexFromSectionY(y));
                }
            }
        }
        return new LatticeRenderRegion(level, minX, minY, minZ, sections);
    }

    private BlockPos worldPos(BlockPos pos) {
        double[] c = t.cellCentre(pos.getX(), pos.getY(), pos.getZ());
        return probe.set(Math.floor(c[0]), Math.floor(c[1]), Math.floor(c[2]));
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        int there = world.getBrightness(layer, worldPos(pos));
        // A column the client has no lattice light for (the server sends the light of every chunk with data
        // and of the eight columns around it, D163) has no content near it: the light there is the world's
        // (D161), not the 0 of an unlit column.
        if (!getLightEngine().lightOnInColumn(SectionPos.getZeroNode(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ())))) return there;
        int own = getLightEngine().getLayerListener(layer).getLightValue(pos);
        // Inside an opaque lattice block there is no light, as in vanilla (smooth lighting reads these
        // cells); the world's value there is the light of the whole split cell or cover (D165).
        if (getBlockState(pos).isSolidRender()) return own;
        return layer == LightLayer.BLOCK ? ComposedLight.block(own, there) : ComposedLight.sky(own, there);
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return world.getBlockTint(worldPos(pos), resolver);
    }

    public ClientLatticeLevel lattice() {
        return lattice;
    }
}
//#else
//$$ package gulliverblocks.client;
//$$
//$$ import net.minecraft.client.multiplayer.ClientLevel;
//$$ import net.minecraft.client.renderer.chunk.RenderRegionCache;
//$$ import net.minecraft.client.renderer.chunk.RenderSectionRegion;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.SectionPos;
//$$ import net.minecraft.world.level.ColorResolver;
//$$ import net.minecraft.world.level.LightLayer;
//$$
//$$ /**
//$$  * The client view a lattice section is meshed against, before 26.2 (D414): vanilla's region and its constructor
//$$  * are package-private there, so the region is vanilla's own (RenderRegionCache) tagged with its lattice level,
//$$  * and MixinRenderSectionRegionLattice answers its light and tints with the rules of 26.2's subclass: light
//$$  * composed with the world's at the same spot (D38), biome tints from the world there.
//$$  */
//$$ public final class LatticeRenderRegion {
//$$     private LatticeRenderRegion() {}
//$$
//#if MC >= 1.21.2
//$$     public static RenderSectionRegion create(ClientLatticeLevel level, SectionPos centre) {
//$$         RenderSectionRegion region = new RenderRegionCache().createRegion(level, centre.asLong());
//$$         ((LatticeRegionAccess) region).gb$setLattice(level);
//$$         return region;
//$$     }
//#else
//$$     /** Before 1.21.2 the region is vanilla's chunk region, null for an empty section. */
//$$     public static @org.jspecify.annotations.Nullable RenderSectionRegion create(ClientLatticeLevel level, SectionPos centre) {
//#if MC >= 1.20.5
//$$         RenderSectionRegion region = new RenderRegionCache().createRegion(level, centre);
//#else
//$$         RenderSectionRegion region = new RenderRegionCache().createRegion(level, centre.origin().offset(-1, -1, -1), centre.origin().offset(16, 16, 16), 1);
//#endif
//$$         if (region != null) ((LatticeRegionAccess) region).gb$setLattice(level);
//$$         return region;
//$$     }
//#endif
//$$
//$$     private static BlockPos worldPos(ClientLatticeLevel lattice, BlockPos pos) {
//$$         double[] c = lattice.transform().cellCentre(pos.getX(), pos.getY(), pos.getZ());
//$$         return BlockPos.containing(c[0], c[1], c[2]);
//$$     }
//$$
//$$     /** The light of a lattice region's cell (26.2's LatticeRenderRegion.getBrightness). */
//#if MC >= 1.21.2
//$$     public static int brightness(RenderSectionRegion region, ClientLatticeLevel lattice, LightLayer layer, BlockPos pos) {
//#else
//$$     public static int brightness(net.minecraft.world.level.BlockAndTintGetter region, ClientLatticeLevel lattice, LightLayer layer, BlockPos pos) {
//#endif
//$$         ClientLevel world = lattice.parent();
//$$         int there = world.getBrightness(layer, worldPos(lattice, pos));
//#if MC >= 1.21.2
//$$         if (!region.getLightEngine().lightOnInColumn(SectionPos.getZeroNode(SectionPos.blockToSectionCoord(pos.getX()),
//$$                 SectionPos.blockToSectionCoord(pos.getZ())))) return there;
//$$         int own = region.getLightEngine().getLayerListener(layer).getLightValue(pos);
//$$         if (region.getBlockState(pos).isSolidRender()) return own;
//#else
//$$         // before 1.21.2 the column's light is asked through any section of it
//$$         if (!region.getLightEngine().lightOnInSection(SectionPos.of(pos))) return there;
//$$         int own = region.getLightEngine().getLayerListener(layer).getLightValue(pos);
//$$         if (region.getBlockState(pos).isSolidRender(region, pos)) return own;
//#endif
//$$         return layer == LightLayer.BLOCK ? ComposedLight.block(own, there) : ComposedLight.sky(own, there);
//$$     }
//$$
//$$     /** A lattice region's tint: the world's at the cell (26.2's LatticeRenderRegion.getBlockTint). */
//$$     public static int tint(ClientLatticeLevel lattice, BlockPos pos, ColorResolver resolver) {
//$$         return lattice.parent().getBlockTint(worldPos(lattice, pos), resolver);
//$$     }
//$$ }
//#endif
