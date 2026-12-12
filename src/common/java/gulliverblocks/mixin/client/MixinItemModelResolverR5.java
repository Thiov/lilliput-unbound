//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledItems;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every item render state is filled here (held, dropped, framed, in the GUI):
 * the scale it is drawn at follows from the stack's scale, the context and
 * who holds it (ScaledItems.factor; round 5, D260).
 */
@Mixin(ItemModelResolver.class)
public abstract class MixinItemModelResolverR5 {
    @Inject(method = "updateForTopItem", at = @At("TAIL"))
    private void gb$r5iScaleOf(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext, @Nullable Level level,
                               @Nullable ItemOwner owner, int seed, CallbackInfo ci) {
        ((ScaledItems.State) output).gb$r5iSetScale(ScaledItems.factor(displayContext, item, owner));
    }
}
//#endif
