package gulliverblocks.mixin;

import gulliverblocks.lattice.Climate;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Temperature inside a lattice's precipitation tick is the world's at the mapped spot (Climate). */
@Mixin(Biome.class)
public abstract class MixinBiomeClimate {
    //#if MC >= 1.21.2
    @Shadow
    private float getHeightAdjustedTemperature(BlockPos pos, int seaLevel) {
        throw new AssertionError();
    }
    //#else
    //$$ @Shadow
    //$$ private float getHeightAdjustedTemperature(BlockPos pos) {
    //$$     throw new AssertionError();
    //$$ }
    //#endif

    @Unique
    private static final ThreadLocal<Boolean> GB$INSIDE = ThreadLocal.withInitial(() -> false);

    @Inject(method = "getTemperature", at = @At("HEAD"), cancellable = true)
    //#if MC >= 1.21.2
    private void gb$worldTemperature(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
    //#else
    //$$ private void gb$worldTemperature(BlockPos pos, CallbackInfoReturnable<Float> cir) {
    //#endif
        LatticeLevel l = Climate.active();
        if (l == null || GB$INSIDE.get()) return;
        GB$INSIDE.set(true);
        try {
            //#if MC >= 1.21.2
            cir.setReturnValue(getHeightAdjustedTemperature(Climate.toWorld(l, pos), l.parent().getSeaLevel()));
            //#else
            //$$ cir.setReturnValue(getHeightAdjustedTemperature(Climate.toWorld(l, pos)));
            //#endif
        } finally {
            GB$INSIDE.set(false);
        }
    }
}
