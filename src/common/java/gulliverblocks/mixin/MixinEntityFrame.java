package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every entity carries its Scale Frame state (DESIGN.md 7.3); dimensions of
 * a framed body are its frame's, and fluid heights (measured in the frame)
 * read in world units outside it.
 */
@Mixin(Entity.class)
public abstract class MixinEntityFrame implements ScaleFrame.Body {
    @Unique
    private ScaleFrame.@Nullable State gb$frameState;

    @Override
    public ScaleFrame.@Nullable State gb$frame() {
        return gb$frameState;
    }

    @Override
    public ScaleFrame.State gb$frameOrCreate() {
        if (gb$frameState == null) gb$frameState = new ScaleFrame.State();
        return gb$frameState;
    }

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void gb$frameDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions d = ScaleFrame.bodyDimensions((Entity) (Object) this, cir.getReturnValue());
        if (d != null) cir.setReturnValue(d);
    }

    @Inject(method = "getFluidHeight(Lnet/minecraft/tags/TagKey;)D", at = @At("RETURN"), cancellable = true)
    private void gb$fluidHeight(TagKey<Fluid> type, CallbackInfoReturnable<Double> cir) {
        ScaleFrame.State s = gb$frameState;
        if (s != null && s.lattice() != 0 && !s.active()) cir.setReturnValue(Math.scalb(cir.getReturnValue(), s.lattice()));
    }
}
