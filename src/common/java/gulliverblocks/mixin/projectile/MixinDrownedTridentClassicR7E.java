//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import gulliverblocks.api.ItemScale;
//$$ import net.minecraft.world.entity.monster.Drowned;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.Items;
//$$ import net.minecraft.world.level.ItemLike;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Before 1.21.2 a drowned throws a new plain trident, not its own: the thrown one takes the held trident's scale, so
//$$  * it is born at that scale and a trident too big for the drowned is refused (D450, MixinServerLevelProjectileR6P).
//$$  */
//$$ @Mixin(Drowned.class)
//$$ public abstract class MixinDrownedTridentClassicR7E {
//$$     @Redirect(method = "performRangedAttack", at = @At(value = "NEW", target = "(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/item/ItemStack;"))
//$$     private ItemStack gb$r7eHeldTridentScale(ItemLike item) {
//$$         ItemStack thrown = new ItemStack(item);
//$$         ItemStack held = ((Drowned) (Object) this).getMainHandItem();
//$$         int k = held.is(Items.TRIDENT) ? ItemScale.of(held) : 0;
//$$         return k == 0 ? thrown : ItemScale.with(thrown, k);
//$$     }
//$$ }
//#endif
