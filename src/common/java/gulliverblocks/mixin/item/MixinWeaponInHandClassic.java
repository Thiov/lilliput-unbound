//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.version.classic.Old;
//$$ import net.minecraft.world.InteractionHand;
//$$ import net.minecraft.world.entity.LivingEntity;
//$$ import net.minecraft.world.entity.Mob;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * {@code getWeaponItem}'s hooks ({@code MixinPlayerTooBigR6}, {@code MixinLivingEntityHoldingR7E}) before 1.20.5, where a
//$$  * player's attack reads its main hand directly: a weapon too big or too small to hold is none (D310, D371).
//$$  */
//$$ @Mixin(Player.class)
//$$ public abstract class MixinWeaponInHandClassic {
//$$     @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
//$$     private ItemStack gb$r6iWeapon(Player self) {
//$$         return Old.weaponOf(self);
//$$     }
//$$
//$$     @Redirect(method = "attack", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/player/Player;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
//$$     private ItemStack gb$r6iWeaponInHand(Player self, InteractionHand hand) {
//$$         return Old.weaponOf(self);
//$$     }
//$$ }
//#endif
