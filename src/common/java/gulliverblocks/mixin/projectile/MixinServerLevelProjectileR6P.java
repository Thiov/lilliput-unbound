package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mob's projectile that isn't made from an item (a blaze's or ghast's fireball, a wither skull, a breeze's wind
 * charge, a llama's spit) is born at the mob's body lattice when it enters the world (round 6, D345). Lattice
 * levels override addFreshEntity (their entities are exported), so this sees world additions only.
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelProjectileR6P {
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void gb$r6pMobProjectile(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ProjectileScale.added((ServerLevel) (Object) this, entity);
    }
}
