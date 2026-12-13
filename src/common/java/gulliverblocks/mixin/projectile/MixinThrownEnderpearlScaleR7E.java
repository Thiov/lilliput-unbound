package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A scaled pearl's endermite is of its lattice, and its teleport damage is scaled (round 7, D378). */
@Mixin(ThrownEnderpearl.class)
public abstract class MixinThrownEnderpearlScaleR7E {
    @ModifyArg(method = "onHit", at = @At(value = "INVOKE",
    //#if MC >= 1.20.5
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    //#else
    //$$         target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    //#endif
    private Entity gb$r7eEndermite(Entity made) {
        ProjectileScale.pearlBody((Projectile) (Object) this, made);
        return made;
    }

    //#if MC >= 1.21.2
    @ModifyArg(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            index = 2)
    //#else
    //$$ @ModifyArg(method = "onHit", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", ordinal = 0),
    //$$         index = 1)
    //#endif
    private float gb$r7ePearlDamage(float damage) {
        Projectile self = (Projectile) (Object) this;
        Entity owner = self.getOwner();
        return owner instanceof ServerPlayer ? ProjectileScale.pearlDamage(self, owner, damage) : damage;
    }
}
