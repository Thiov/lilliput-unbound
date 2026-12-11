package gulliverblocks.mixin;

import gulliverblocks.matter.Hanging;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.blockscan.BlockMatcher;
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

    /** Vanilla's block scan reads chunk sections, where a lattice level's covers are air: the wall is checked block by block. */
    @Redirect(method = "survives", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/blockscan/BlockMatcher;allMatched()Z"))
    private boolean gb$r6eMarkerWall(BlockMatcher matcher) {
        return matcher.allMatched() || Hanging.markersSupported();
    }
}
