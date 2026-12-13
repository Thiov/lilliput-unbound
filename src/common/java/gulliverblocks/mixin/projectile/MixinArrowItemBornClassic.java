//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.item.ArrowItem;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.SpectralArrowItem;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinArrowBornClassicR6P} before 1.20.5: an arrow doesn't know its item, the item that makes it does (D450). */
//$$ @Mixin({ArrowItem.class, SpectralArrowItem.class})
//$$ public abstract class MixinArrowItemBornClassic {
//$$     @Inject(method = "createArrow", at = @At("RETURN"))
//$$     private void gb$r6pArrowBorn(Level level, ItemStack stack, LivingEntity shooter, CallbackInfoReturnable<AbstractArrow> cir) {
//$$         if (!level.isClientSide()) ProjectileScale.born(cir.getReturnValue(), stack);
//$$     }
//$$ }
//#endif
