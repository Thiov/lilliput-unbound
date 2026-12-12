package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/**
 * A projectile is born at its item's scale (round 6, D345): every launch of an item-made projectile (bows,
 * crossbows, tridents, snowballs, eggs, pearls, potions, XP bottles, wind charges, fireworks, fishing rods,
 * dispensers, mobs' ranged attacks) passes {@code Projectile.spawnProjectile} with the item, before the shot;
 * the shot's power is then vanilla's in the projectile's own frame.
 */
@Mixin(Projectile.class)
public abstract class MixinProjectileScaleR6P {
    //#if MC >= 1.21.2
    @Inject(method = "spawnProjectile(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Consumer;)Lnet/minecraft/world/entity/projectile/Projectile;",
            at = @At("HEAD"))
    private static void gb$r6pBorn(Projectile projectile, ServerLevel level, ItemStack itemStack, Consumer<?> shootFunction,
                                   CallbackInfoReturnable<Projectile> cir) {
        ProjectileScale.born(projectile, itemStack);
    }

    //#else
    //$$ // (born where the item makes them before 1.21.2: MixinArrowBornClassicR6P, MixinThrowableBornClassicR6P, the firework's mixin)
    //$$
    //#endif
    @ModifyVariable(method = "shoot", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float gb$r6pShotPower(float pow) {
        return ProjectileScale.shotPower((Projectile) (Object) this, pow);
    }
}
