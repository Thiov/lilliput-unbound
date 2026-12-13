//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.version.classic.Old;
//$$ import net.minecraft.world.entity.Mob;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinWeaponInHandClassic} for mobs: a weapon a mob can't hold does nothing in its hit (D371). */
//$$ @Mixin(Mob.class)
//$$ public abstract class MixinMobWeaponClassic {
//$$     @Redirect(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
//$$     private ItemStack gb$r7eMobWeapon(Mob self) {
//$$         return Old.weaponOf(self);
//$$     }
//$$ }
//#endif
