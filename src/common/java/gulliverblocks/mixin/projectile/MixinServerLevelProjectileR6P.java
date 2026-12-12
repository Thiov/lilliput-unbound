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
    //#if MC >= 1.21.2
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void gb$r6pMobProjectile(Entity entity, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$r6pMobProjectile(Entity entity, CallbackInfoReturnable<Boolean> cir) {
    //$$     // before 1.21.2: a mob's shot with a weapon too big for it never flies (MixinProjectileHoldingR7E's rule, D450)
    //$$     if (entity instanceof net.minecraft.world.entity.projectile.AbstractArrow a && entity.tickCount == 0
    //$$             && gulliverblocks.matter.MobGear.shotRefused(a, a.getPickupItemStackOrigin())) {
    //$$         cir.setReturnValue(false);
    //$$         return;
    //$$     }
    //#endif
        ProjectileScale.added((ServerLevel) (Object) this, entity);
    }
}
