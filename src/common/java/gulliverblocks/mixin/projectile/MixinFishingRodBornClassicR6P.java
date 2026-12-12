//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.projectile.ProjectileScale;
//$$ import net.minecraft.world.InteractionHand;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.entity.projectile.Projectile;
//$$ import net.minecraft.world.item.FishingRodItem;
//$$ import net.minecraft.world.level.Level;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Before 1.21.2 a fishing rod's bobber is made and added without Projectile.spawnProjectile: it is born at the rod's
//$$  * scale where it is added, its cast speed (set when it is made) then scaled, as spawnProjectile does on the newer
//$$  * versions (D450).
//$$  */
//$$ @Mixin(FishingRodItem.class)
//$$ public abstract class MixinFishingRodBornClassicR6P {
//$$     @Redirect(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
//$$     private boolean gb$r6pRodBorn(Level level, Entity hook, Level useLevel, Player player, InteractionHand hand) {
//$$         if (hook instanceof Projectile p && !level.isClientSide()) ProjectileScale.born(p, player.getItemInHand(hand));
//$$         return level.addFreshEntity(hook);
//$$     }
//$$ }
//#endif
