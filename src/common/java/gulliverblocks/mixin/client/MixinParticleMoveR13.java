package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledParticles;
import net.minecraft.client.particle.EndRodParticle;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SuspendedTownParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A scaled particle moves by its speed times its size (D530): its speed, gravity, wind and drag stay vanilla's numbers. */
@Mixin({Particle.class, EndRodParticle.class, FlameParticle.class, SuspendedTownParticle.class})
public abstract class MixinParticleMoveR13 {
    @ModifyVariable(method = "move(DDD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double gb$r13MoveX(double v) {
        return v * ((ScaledParticles.Tree) this).gb$r7eTree();
    }

    @ModifyVariable(method = "move(DDD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double gb$r13MoveY(double v) {
        return v * ((ScaledParticles.Tree) this).gb$r7eTree();
    }

    @ModifyVariable(method = "move(DDD)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private double gb$r13MoveZ(double v) {
        return v * ((ScaledParticles.Tree) this).gb$r7eTree();
    }
}
