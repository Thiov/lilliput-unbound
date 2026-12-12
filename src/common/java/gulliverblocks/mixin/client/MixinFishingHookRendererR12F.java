package gulliverblocks.mixin.client;

import gulliverblocks.client.ItemCheck;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The fishing line of a scaled rod (round 12, R12-fishline.md). The item check reads where the line starts once
 * vanilla, Gulliver and Lilliput have placed it.
 */
@Mixin(FishingHookRenderer.class)
public abstract class MixinFishingHookRendererR12F {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/FishingHook;Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;F)V",
            at = @At("TAIL"))
    private void gb$r12fProbe(FishingHook hook, FishingHookRenderState state, float partialTicks, CallbackInfo ci) {
        if (ItemCheck.ENABLED && hook.getPlayerOwner() != null)
            ItemCheck.fishingLine(hook.getPosition(partialTicks).add(state.lineOriginOffset).add(0.0D, 0.25D, 0.0D),
                    hook.getPlayerOwner().getEyePosition(partialTicks));
    }
}
