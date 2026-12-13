//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.matter.Hanging;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
//#if MC >= 26.3
import net.minecraft.world.level.blockscan.BlockMatcher;
//#endif
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Item frames and paintings of a lattice (D342): the box vanilla computes from their lattice block position is mapped
 * to the world; a painting's support check counts the markers of a scaled wall (a normal wall seen from a 1/8 frame)
 * as the solid blocks they stand for.
 */
@Mixin(HangingEntity.class)
public abstract class MixinHangingEntityR6E {
    @Shadow
    protected abstract AABB calculateSupportBox();

    @Inject(method = "recalculateBoundingBox", at = @At("RETURN"))
    private void gb$r6eBoxToWorld(CallbackInfo ci) {
        Hanging.toWorld((Entity) (Object) this);
    }

    @Inject(method = "survives", at = @At("HEAD"))
    private void gb$r6eMarkerSupport(CallbackInfoReturnable<Boolean> cir) {
        Hanging.markersSupport(((Entity) (Object) this).level(), calculateSupportBox(), (HangingEntity) (Object) this);
    }

    //#if MC >= 26.3 && FORGE
    //$$ /** As below; Forge's patch scans for a block that does not support (true: one was found). */
    //$$ @Redirect(method = "survives", at = @At(value = "INVOKE",
    //$$         // loader patch
    //$$         target = "Lnet/minecraft/world/level/blockscan/BlockMatcher;forEachUntil(Lnet/minecraft/world/level/blockscan/BlockStateConsumer;)Z"))
    //$$ private boolean gb$r6eMarkerWall(BlockMatcher matcher, net.minecraft.world.level.blockscan.BlockStateConsumer unsupported) {
    //$$     return matcher.forEachUntil(unsupported) && !Hanging.markersSupported();
    //$$ }
    //#elif MC >= 26.3
    /** Vanilla's block scan reads chunk sections, where a lattice level's covers are air: the wall is checked block by block. */
    @Redirect(method = "survives", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/blockscan/BlockMatcher;allMatched()Z"))
    private boolean gb$r6eMarkerWall(BlockMatcher matcher) {
        return matcher.allMatched() || Hanging.markersSupported();
    }
    //#else
    //$$ /** Vanilla's wall check reads the blocks one by one; the markers of a scaled wall count as the blocks they stand for. */
    //$$ @Redirect(method = "survives", at = @At(value = "INVOKE",
    //$$         target = "Ljava/util/stream/Stream;allMatch(Ljava/util/function/Predicate;)Z"))
    //$$ private boolean gb$r6eMarkerWall(java.util.stream.Stream<?> stream, java.util.function.Predicate<Object> test) {
    //$$     return stream.allMatch(test) || Hanging.markersSupported();
    //$$ }
    //#endif
}
//#endif
