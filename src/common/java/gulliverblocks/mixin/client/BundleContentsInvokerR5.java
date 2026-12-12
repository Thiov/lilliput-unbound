//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

//#if MC >= 26.1
import net.minecraft.world.item.ItemStackTemplate;
//#else
//$$ import net.minecraft.world.item.ItemStack;
//$$ import org.apache.commons.lang3.math.Fraction;
//#endif
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Bundle contents with their selected item kept (round 5, D263: the bundle tooltip's copy with the bundle's scale). */
@Mixin(BundleContents.class)
public interface BundleContentsInvokerR5 {
    //#if MC >= 26.1
    @Invoker("<init>")
    static BundleContents gb$r5iNewContents(List<ItemStackTemplate> items, int selectedItem) {
        throw new AssertionError();
    }
    //#else
    //$$ /** Before 26.1 the contents carry their weight. */
    //$$ @Invoker("<init>")
    //$$ static BundleContents gb$r5iNewContents(List<ItemStack> items, Fraction weight, int selectedItem) {
    //$$     throw new AssertionError();
    //$$ }
    //#endif
}
//#endif
