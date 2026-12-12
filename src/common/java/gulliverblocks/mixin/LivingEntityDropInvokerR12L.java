//#if MC >= 1.21.2
package gulliverblocks.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Round 12 life (self-test): the item a body drops from its hand or spills, made but not yet added (D436). */
@Mixin(LivingEntity.class)
public interface LivingEntityDropInvokerR12L {
    @Invoker("createItemStackToDrop")
    ItemEntity gb$r12lCreateDrop(ItemStack stack, boolean randomly, boolean thrownFromHand);
}
//#endif
