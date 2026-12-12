//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledThings;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The size a scaled thing is drawn at (D343), set by MixinEntityRendererR6E. */
@Mixin(EntityRenderState.class)
public abstract class MixinEntityRenderStateR6E implements ScaledThings.Drawn {
    @Unique
    private float gb$r6eDrawnSize = 1.0F;

    @Override
    public float gb$r6eDrawnSize() {
        return gb$r6eDrawnSize;
    }

    @Override
    public void gb$r6eSetDrawnSize(float size) {
        gb$r6eDrawnSize = size;
    }
}
//#endif
