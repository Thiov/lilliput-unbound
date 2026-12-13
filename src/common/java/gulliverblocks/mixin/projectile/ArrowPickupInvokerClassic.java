//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.projectile;
//$$
//$$ import net.minecraft.world.entity.projectile.AbstractArrow;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.gen.Invoker;
//$$
//$$ /** The item an arrow is picked up as (made on demand before 1.20.5). */
//$$ @Mixin(AbstractArrow.class)
//$$ public interface ArrowPickupInvokerClassic {
//$$     @Invoker("getPickupItem")
//$$     ItemStack gb$pickupItem();
//$$ }
//#endif
