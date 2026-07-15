package gulliverblocks.mixin.client;

import gulliverblocks.client.ScaledTntRenderState;
import net.minecraft.client.renderer.entity.state.TntRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(TntRenderState.class)
public abstract class MixinTntRenderState implements ScaledTntRenderState {

    @Unique
    private float gulliverblocks$scale = 1.0F;

    @Override
    public float gulliverblocks$scale() {
        return gulliverblocks$scale;
    }

    @Override
    public void gulliverblocks$scale(float scale) {
        this.gulliverblocks$scale = scale;
    }
}
