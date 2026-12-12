package gulliverblocks.mixin.projectile;

import gulliverblocks.frame.ScaleFrame;
import gulliverblocks.projectile.ProjectileScale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A firework of a scale (round 6, D345): a free rocket (launched from a block, a crossbow or a dispenser) flies in
 * its lattice's Scale Frame (acceleration, lift and the blocks it hits are its scale's); a rocket held by a gliding
 * body boosts it towards vanilla's speed in the rocket's units and stays unframed (it sits in the body's hand, in
 * world coordinates). It bursts in the world: its damage radius is vanilla's 5 blocks in its units.
 */
@Mixin(FireworkRocketEntity.class)
public abstract class MixinFireworkRocketScaleR6P {
    @Unique
    private boolean gb$r6pFramed;

    @Shadow
    private boolean isAttachedToEntity() {
        return false;
    }

    //#if MC >= 1.21.2
    @Shadow
    private void explode(ServerLevel level) {
    }
    //#else
    //$$ @Shadow
    //$$ private void explode() {
    //$$ }
    //$$
    //$$ /** Born at its item's scale (D450): every made-from-an-item rocket passes this constructor. */
    //$$ @Inject(method = "<init>(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V", at = @At("RETURN"))
    //$$ private void gb$r6pBorn(net.minecraft.world.level.Level level, double x, double y, double z, net.minecraft.world.item.ItemStack stack, CallbackInfo ci) {
    //$$     if (!level.isClientSide()) ProjectileScale.born((FireworkRocketEntity) (Object) this, stack);
    //$$ }
    //#endif

    @Inject(method = "tick", at = @At("HEAD"))
    private void gb$r6pTickEnter(CallbackInfo ci) {
        FireworkRocketEntity self = (FireworkRocketEntity) (Object) this;
        gb$r6pFramed = !isAttachedToEntity() && !self.level().isClientSide() && ScaleFrame.enterBody(self);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void gb$r6pTickExit(CallbackInfo ci) {
        if (!gb$r6pFramed) return;
        gb$r6pFramed = false;
        ScaleFrame.exit((FireworkRocketEntity) (Object) this);
    }

    /** The burst is about the bodies around it: in the world, in world units (D140). */
    //#if MC >= 1.21.2
    @Inject(method = "explode", at = @At("HEAD"), cancellable = true)
    private void gb$r6pBurstInWorld(ServerLevel level, CallbackInfo ci) {
        FireworkRocketEntity self = (FireworkRocketEntity) (Object) this;
        if (ScaleFrame.activeFrame(self) == null) return;
        ci.cancel();
        ScaleFrame.outside(self, () -> {
            if (self.level() instanceof ServerLevel world) explode(world);
        });
    }
    //#else
    //$$ @Inject(method = "explode", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$r6pBurstInWorld(CallbackInfo ci) {
    //$$     FireworkRocketEntity self = (FireworkRocketEntity) (Object) this;
    //$$     if (ScaleFrame.activeFrame(self) == null) return;
    //$$     ci.cancel();
    //$$     ScaleFrame.outside(self, this::explode);
    //$$ }
    //#endif

    /** The boost of a gliding body: vanilla's 1.5 blocks a tick (and 0.1 push) in the rocket's units. */
    @ModifyConstant(method = "tick", constant = {@Constant(doubleValue = 1.5D), @Constant(doubleValue = 0.1D)})
    private double gb$r6pBoost(double c) {
        int k = ProjectileScale.lattice((FireworkRocketEntity) (Object) this);
        return k == 0 ? c : c * ProjectileScale.size(k);
    }

    @ModifyConstant(method = "dealExplosionDamage", constant = @Constant(doubleValue = 5.0D))
    private double gb$r6pBurstRadius(double r) {
        int k = ProjectileScale.lattice((FireworkRocketEntity) (Object) this);
        return k == 0 ? r : r * ProjectileScale.size(k);
    }

    @ModifyConstant(method = "dealExplosionDamage", constant = @Constant(doubleValue = 25.0D))
    private double gb$r6pBurstRadiusSq(double r) {
        int k = ProjectileScale.lattice((FireworkRocketEntity) (Object) this);
        return k == 0 ? r : r * ProjectileScale.size(2 * k);
    }
}
