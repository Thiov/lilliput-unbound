//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.world.InteractionHand;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.entity.projectile.windcharge.WindCharge;
//$$ import net.minecraft.world.item.WindChargeItem;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** Before 1.21.2 a thrown wind charge is born at its item's scale just before its shot (D450), as spawnProjectile does later. */
//$$ @Mixin(WindChargeItem.class)
//$$ public abstract class MixinWindChargeBornClassicR6P {
//$$     @Redirect(method = "use", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/projectile/windcharge/WindCharge;shootFromRotation(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
//$$     private void gb$r6pChargeBorn(WindCharge charge, Entity shooter, float xRot, float yRot, float roll, float power, float uncertainty,
//$$                                   Level level, Player player, InteractionHand hand) {
//$$         ProjectileScale.born(charge, player.getItemInHand(hand));
//$$         charge.shootFromRotation(shooter, xRot, yRot, roll, power, uncertainty);
//$$     }
//$$ }
//#endif
