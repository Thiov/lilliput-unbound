//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledItems;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The size a dropped item is drawn at (round 5, D260), set by MixinItemEntityRendererR5. */
@Mixin(ItemEntityRenderState.class)
public abstract class MixinItemEntityRenderStateR5 implements ScaledItems.Drop {
    @Unique
    private float gb$r5iDropSize = 1.0F;

    @Override
    public float gb$r5iDropSize() {
        return gb$r5iDropSize;
    }

    @Override
    public void gb$r5iSetDropSize(float size) {
        gb$r5iDropSize = size;
    }
}
//#endif
