package gulliverblocks.mixin.projectile;

import gulliverblocks.matter.MobGear;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/** A mob's shot from a launcher or trident too big for it never leaves (round 7, D376): the projectile isn't added. */
@Mixin(Projectile.class)
public abstract class MixinProjectileHoldingR7E {
    //#if MC >= 1.21.2
    @Inject(method = "spawnProjectile(Lnet/minecraft/world/entity/projectile/Projectile;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Consumer;)Lnet/minecraft/world/entity/projectile/Projectile;",
            at = @At("HEAD"), cancellable = true)
    private static void gb$r7eRefusedShot(Projectile projectile, ServerLevel level, ItemStack itemStack, Consumer<?> shootFunction,
                                          CallbackInfoReturnable<Projectile> cir) {
        if (MobGear.shotRefused(projectile, itemStack)) cir.setReturnValue(projectile);
    }
    //#else
    //$$ // (before 1.21.2 a refused shot is refused where it is added: MixinServerLevelProjectileR6P)
    //#endif
}
