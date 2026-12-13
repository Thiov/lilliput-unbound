//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.core.Position;
//$$ import net.minecraft.core.dispenser.AbstractProjectileDispenseBehavior;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** A dispensed arrow is born at its item's scale before it is shot (D450; {@code MixinArrowItemBornClassic} for bows). */
//$$ @Mixin(AbstractProjectileDispenseBehavior.class)
//$$ public abstract class MixinDispensedArrowBornClassic {
//$$     @Shadow
//$$     protected abstract Projectile getProjectile(Level level, Position position, ItemStack stack);
//$$
//$$     @Redirect(method = "execute", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/core/dispenser/AbstractProjectileDispenseBehavior;getProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/Position;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/projectile/Projectile;"))
//$$     private Projectile gb$r6pArrowBorn(AbstractProjectileDispenseBehavior self, Level level, Position position, ItemStack stack) {
//$$         Projectile made = getProjectile(level, position, stack);
//$$         if (made instanceof AbstractArrow arrow) ProjectileScale.born(arrow, stack);
//$$         return made;
//$$     }
//$$ }
//#endif
