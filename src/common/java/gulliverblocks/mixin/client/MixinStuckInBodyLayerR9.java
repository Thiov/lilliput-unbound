//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ClientProjectiles;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Each arrow stuck in a player is drawn at its own size (play-test 7, D406): the i-th one vanilla draws is the i-th
 * that stuck, of the lattice the server said. On top of Gulliver's own-size rule (#35), so the arrow keeps its size
 * next to the body: a 1/8 arrow is an eighth of a normal one in a normal player, a normal one's proportion in a 1/8 one.
 */
@Mixin(StuckInBodyLayer.class)
public abstract class MixinStuckInBodyLayerR9 {
    @Unique
    private int gb$r9Index;

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At("HEAD"))
    private void gb$r9StuckStart(PoseStack pose, SubmitNodeCollector buf, int light, AvatarRenderState state, float yRot, float xRot, CallbackInfo ci) {
        gb$r9Index = 0;
    }

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/layers/StuckInBodyLayer;submitStuckItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFFI)V"))
    private void gb$r9StuckSize(PoseStack pose, SubmitNodeCollector buf, int light, AvatarRenderState state, float yRot, float xRot, CallbackInfo ci) {
        int i = gb$r9Index++;
        if (!((Object) this instanceof ArrowLayer<?>)) return;
        float f = ClientProjectiles.stuckFactor(state.id, i);
        if (f != 1.0F) pose.scale(f, f, f);
    }
}
//#endif
