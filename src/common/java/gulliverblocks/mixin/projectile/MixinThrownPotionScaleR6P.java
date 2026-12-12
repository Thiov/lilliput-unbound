package gulliverblocks.mixin.projectile;

import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * A thrown potion's splash at its scale (round 6, D346): vanilla's 4-block reach (2 up and down) in the potion's
 * units for water's work (extinguishing, hurting water-sensitive bodies, rehydrating axolotls); the effects'
 * reach is MixinThrownSplashPotionScaleR6P's. The landing runs in the world (D140), so the distances are world
 * units scaled by 2^k.
 */
@Mixin(AbstractThrownPotion.class)
public abstract class MixinThrownPotionScaleR6P {
    //#if MC >= 1.21.2
    @ModifyConstant(method = "affectEntitiesAround", constant = {@Constant(doubleValue = 4.0D), @Constant(doubleValue = 2.0D)})
    //#else
    //$$ // before 1.21.5 one potion class: the water splash, the potion splash and the cloud are its own methods
    //$$ @ModifyConstant(method = {"applyWater", "applySplash"}, constant = {@Constant(doubleValue = 4.0D), @Constant(doubleValue = 2.0D)})
    //#endif
    private double gb$r6pReach(double d) {
        int k = ProjectileScale.lattice((AbstractThrownPotion) (Object) this);
        return k == 0 ? d : d * ProjectileScale.size(k);
    }

    //#if MC >= 1.21.2
    @ModifyConstant(method = "affectEntitiesAround", constant = @Constant(doubleValue = 16.0D))
    //#else
    //$$ @ModifyConstant(method = {"applyWater", "applySplash"}, constant = @Constant(doubleValue = 16.0D))
    //#endif
    private double gb$r6pReachSq(double d) {
        int k = ProjectileScale.lattice((AbstractThrownPotion) (Object) this);
        return k == 0 ? d : d * ProjectileScale.size(2 * k);
    }
    //#if MC < 1.21.2
    //$$
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "makeAreaOfEffectCloud", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/AreaEffectCloud;setRadius(F)V"))
    //$$ private void gb$r6pCloudRadius(net.minecraft.world.entity.AreaEffectCloud cloud, float radius) {
    //$$     int k = ProjectileScale.lattice((AbstractThrownPotion) (Object) this);
    //$$     if (k != 0) {
    //$$         cloud.addTag(ProjectileScale.CLOUD + k);
    //$$         radius *= (float) ProjectileScale.size(k);
    //$$     }
    //$$     cloud.setRadius(radius);
    //$$ }
    //$$
    //$$ @ModifyConstant(method = "makeAreaOfEffectCloud", constant = @Constant(floatValue = -0.5F))
    //$$ private float gb$r6pCloudShrink(float onUse) {
    //$$     int k = ProjectileScale.lattice((AbstractThrownPotion) (Object) this);
    //$$     return k == 0 ? onUse : onUse * (float) ProjectileScale.size(k);
    //$$ }
    //#endif
}
