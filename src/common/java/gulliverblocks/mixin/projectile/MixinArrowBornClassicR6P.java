//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.world.entity.EntityType;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.Level;
//$$ import org.jspecify.annotations.Nullable;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /**
//$$  * Before 1.21.2 there is no Projectile.spawnProjectile (MixinProjectileScaleR6P's hook): an arrow or trident is born
//$$  * at its item's scale when it is made from it (every made-from-an-item arrow passes this constructor), before it is
//$$  * shot (D450).
//$$  */
//$$ @Mixin(AbstractArrow.class)
//$$ public abstract class MixinArrowBornClassicR6P {
//$$     @Inject(method = "<init>(Lnet/minecraft/world/entity/EntityType;DDDLnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V",
//$$             at = @At("RETURN"))
//$$     private void gb$r6pBorn(EntityType<?> type, double x, double y, double z, Level level, ItemStack pickup, @Nullable ItemStack weapon, CallbackInfo ci) {
//$$         if (!level.isClientSide()) ProjectileScale.born((AbstractArrow) (Object) this, pickup);
//$$     }
//$$ }
//#endif
