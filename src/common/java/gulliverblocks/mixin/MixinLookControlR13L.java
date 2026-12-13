package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A block a framed goal looks at is given in frame coordinates; the head turns in the world (round 13, D517). */
@Mixin(LookControl.class)
public abstract class MixinLookControlR13L {
    @Shadow @Final protected Mob mob;

    @ModifyVariable(method = "setLookAt(DDDFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double gb$r13lLookX(double x) {
        LatticeLevel l = BlockGoals.active(this.mob);
        return l == null ? x : ScaleFrame.toWorld(l, new Vec3(x, 0.0D, 0.0D)).x;
    }

    @ModifyVariable(method = "setLookAt(DDDFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double gb$r13lLookY(double y) {
        LatticeLevel l = BlockGoals.active(this.mob);
        return l == null ? y : ScaleFrame.toWorld(l, new Vec3(0.0D, y, 0.0D)).y;
    }

    @ModifyVariable(method = "setLookAt(DDDFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private double gb$r13lLookZ(double z) {
        LatticeLevel l = BlockGoals.active(this.mob);
        return l == null ? z : ScaleFrame.toWorld(l, new Vec3(0.0D, 0.0D, z)).z;
    }
}
