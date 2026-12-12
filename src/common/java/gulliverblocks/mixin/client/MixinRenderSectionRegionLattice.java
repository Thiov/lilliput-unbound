//#if MC < 26.2
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.ClientLatticeLevel;
//$$ import gulliverblocks.client.LatticeRegionAccess;
//$$ import gulliverblocks.client.LatticeRenderRegion;
//$$ import net.minecraft.client.renderer.chunk.RenderSectionRegion;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.level.ColorResolver;
//$$ import net.minecraft.world.level.LightLayer;
//$$ import net.minecraft.world.level.lighting.LevelLightEngine;
//$$ import org.jspecify.annotations.Nullable;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * Before 26.2 a lattice section is meshed against vanilla's region tagged with its lattice (LatticeRenderRegion,
//$$  * D414): its light and tints are the lattice's rules there, every other region is vanilla's.
//$$  */
//$$ @Mixin(RenderSectionRegion.class)
//#if MC >= 26.1
//$$ public abstract class MixinRenderSectionRegionLattice implements LatticeRegionAccess {
//#else
//$$ // the getter's interface declared too, so that Fabric's intermediary jar renames getBrightness with it (D418)
//$$ public abstract class MixinRenderSectionRegionLattice implements LatticeRegionAccess, net.minecraft.world.level.BlockAndTintGetter {
//#endif
//$$     @Unique
//$$     private @Nullable ClientLatticeLevel gb$latticeLevel;
//$$
//$$     @Shadow
//$$     public abstract LevelLightEngine getLightEngine();
//$$
//$$     @Override
//$$     public void gb$setLattice(ClientLatticeLevel lattice) {
//$$         gb$latticeLevel = lattice;
//$$     }
//$$
//$$     @Override
//$$     public @Nullable ClientLatticeLevel gb$lattice() {
//$$         return gb$latticeLevel;
//$$     }
//$$
//$$     /** The region doesn't declare it (BlockAndLightGetter's default): added here, vanilla's body for other regions. */
//$$     public int getBrightness(LightLayer layer, BlockPos pos) {
//$$         if (gb$latticeLevel != null) return LatticeRenderRegion.brightness((RenderSectionRegion) (Object) this, gb$latticeLevel, layer, pos);
//$$         return getLightEngine().getLayerListener(layer).getLightValue(pos);
//$$     }
//$$
//$$     @Inject(method = "getBlockTint", at = @At("HEAD"), cancellable = true)
//$$     private void gb$latticeTint(BlockPos pos, ColorResolver resolver, CallbackInfoReturnable<Integer> cir) {
//$$         if (gb$latticeLevel != null) cir.setReturnValue(LatticeRenderRegion.tint(gb$latticeLevel, pos, resolver));
//$$     }
//$$ }
//#endif
