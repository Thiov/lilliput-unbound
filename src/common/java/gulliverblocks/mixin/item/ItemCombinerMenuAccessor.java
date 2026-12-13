package gulliverblocks.mixin.item;

import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ResultContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The result container of anvils and smithing tables. */
@Mixin(ItemCombinerMenu.class)
public interface ItemCombinerMenuAccessor {
    @Accessor("resultSlots")
    ResultContainer gb$resultSlots();
    //#if MC < 1.20.5
    //$$
    //$$ @Accessor("inputSlots")
    //$$ net.minecraft.world.Container gb$inputSlots();
    //#endif
}
