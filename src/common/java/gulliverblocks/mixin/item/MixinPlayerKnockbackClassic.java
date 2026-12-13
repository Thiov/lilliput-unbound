//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.item.ItemLaws;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.ai.attributes.Attributes;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.item.enchantment.EnchantmentHelper;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * {@code MixinLivingEntityKnockback} before 1.20.5, where the attack adds the weapon's knockback and the sprint's itself: the
//$$  * weapon's share is scaled in what it gives out (half a block per level).
//$$  */
//$$ @Mixin(Player.class)
//$$ public abstract class MixinPlayerKnockbackClassic {
//$$     @Unique
//$$     private double gb$weaponShare(double strength) {
//$$         Player self = (Player) (Object) this;
//$$         float base = EnchantmentHelper.getKnockbackBonus(self);
    //#if FORGE
//$$         base += (float) self.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
    //#endif
//$$         return base == 0.0F ? strength : strength + (ItemLaws.knockback(self, base) - base) * 0.5D;
//$$     }
//$$
//$$     @ModifyArg(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V", ordinal = 0), index = 0)
//$$     private double gb$knockback(double strength) {
//$$         return gb$weaponShare(strength);
//$$     }
//$$
//$$     @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"))
//$$     private void gb$push(Entity target, double x, double y, double z) {
//$$         double s = Math.hypot(x, z), f = s < 1.0E-9D ? 1.0D : gb$weaponShare(s) / s;
//$$         target.push(x * f, y, z * f);
//$$     }
//$$ }
//#endif
