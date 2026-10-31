package gulliverblocks.mixin.item;

import gulliverblocks.api.ItemScale;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * A block entity's container never takes a stamped stack (D29): the check
 * hoppers, Fabric's {@code InventoryStorage} and NeoForge's container
 * wrappers make before inserting. Chests, barrels, hoppers, dispensers and
 * shulker boxes use {@code Container}'s default, which this replaces;
 * machines with their own rule are hooked one by one. Inside a lattice the
 * boundary strips the stamp before asking, so only foreign scales are
 * refused.
 */
@Mixin(BaseContainerBlockEntity.class)
public abstract class MixinBaseContainerBoundary implements Container {
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return ItemScale.of(stack) == 0;
    }
}
