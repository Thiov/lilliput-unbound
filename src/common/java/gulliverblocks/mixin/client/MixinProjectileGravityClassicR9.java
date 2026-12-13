//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.entity.projectile.LlamaSpit;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.Constant;
//$$ import org.spongepowered.asm.mixin.injection.ModifyConstant;
//$$
//$$ /** {@code MixinProjectileGravityR9} for arrows and llama spit before 1.20.5, whose gravity is a constant of their ticks. */
//$$ @Mixin({AbstractArrow.class, LlamaSpit.class})
//$$ public abstract class MixinProjectileGravityClassicR9 {
//$$     @ModifyConstant(method = "tick", constant = {@Constant(doubleValue = (double) 0.05F), @Constant(doubleValue = (double) -0.06F)}, require = 1, allow = 1)
//$$     private double gb$r9ScaledGravity(double g) {
//$$         Projectile self = (Projectile) (Object) this;
//$$         int k = self.level().isClientSide() ? ClientProjectiles.lattice(self) : 0;
//$$         return k == 0 ? g : Math.scalb(g, k);
//$$     }
//$$ }
//#endif
