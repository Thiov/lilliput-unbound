//#if MC >= 1.21.2
// before 1.21.2 a hurt has no level of its own: the body is always hurt in its own level
package gulliverblocks.mixin.family;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A lattice block hurting a body of the world (a conduit's attack, a dispenser's...) hurts it in its own world
 * (D352): vanilla passes the block's level, and the hurt animation, sounds and death drops would go into the lattice.
 * A framed body keeps its frame rule (damage after the frame, Appendix A).
 */
@Mixin({LivingEntity.class, Player.class, ServerPlayer.class})
public abstract class MixinHurtInWorldR6B {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void gb$r6bInWorld(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (level instanceof LatticeLevel l && self.level() != l && ScaleFrame.activeFrame(self) == null && self.level() instanceof ServerLevel world) {
            cir.setReturnValue(self.hurtServer(world, source, damage));
        }
    }
}
//#endif
