package gulliverblocks.mixin;

import gulliverblocks.matter.EntityItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * An end crystal of lattice k explodes with power 6 x 2^k in world units (D342, as primed TNT, 8.5): a 1/8 crystal is
 * a power-6 blast for 1/8 blocks and a 0.75 puff for normal ones; the world's explosion handles the lattices from there.
 */
@Mixin(EndCrystal.class)
public abstract class MixinEndCrystalR6E {
    //#if MC >= 1.21.2
    @ModifyArg(method = "hurtServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)V"),
            index = 6)
    //#else
    //$$ @ModifyArg(method = "hurt", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
    //$$         index = 6)
    //#endif
    private float gb$r6eCrystalPower(float power) {
        int k = EntityItems.home((Entity) (Object) this);
        float out = k == 0 ? power : (float) (power * Math.scalb(1.0D, k));
        EntityItems.lastCrystalPower = out;
        return out;
    }
}
