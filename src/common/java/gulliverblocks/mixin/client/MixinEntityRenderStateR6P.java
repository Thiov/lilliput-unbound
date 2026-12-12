//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientProjectiles;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The size a projectile of a scale is drawn at (round 6, D345), set when its state is extracted. */
@Mixin(EntityRenderState.class)
public abstract class MixinEntityRenderStateR6P implements ClientProjectiles.State {
    @Unique
    private float gb$r6pScale = 1.0F;

    @Override
    public float gb$r6pScale() {
        return gb$r6pScale;
    }

    @Override
    public void gb$r6pSetScale(float scale) {
        gb$r6pScale = scale;
    }
}
//#endif
