package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeGoldenImages;
import net.minecraft.client.Minecraft;
import net.minecraft.client.quickplay.QuickPlay;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The unattended client checks (golden images, docs/status/P1.md) start with
 * {@code --quickPlaySingleplayer golden}; when that world does not exist yet
 * it is created (superflat) instead of showing vanilla's "invalid world"
 * screen (D160); so does the round-5 player scenario (world "playtest").
 * Does nothing unless {@code -Dlilliput_unbound.golden=true} or {@code playtest=true}.
 */
@Mixin(QuickPlay.class)
public abstract class MixinQuickPlayGolden {
    @Inject(method = "joinSingleplayerWorld", at = @At("HEAD"), cancellable = true)
    private static void gb$createGoldenWorld(Minecraft minecraft, @Nullable String identifier, CallbackInfo ci) {
        //#if MC >= 26.1
        if ((LatticeGoldenImages.ENABLED || gulliverblocks.client.LatticePlayerScenario.ENABLED || gulliverblocks.client.FramePredictionCheck.ENABLED
                || gulliverblocks.client.ShowcaseTour.ENABLED || gulliverblocks.client.WaterShots.ENABLED)
                && LatticeGoldenImages.createWorld(minecraft, identifier)) ci.cancel();
        //#else
        //$$ if ((LatticeGoldenImages.ENABLED || gulliverblocks.client.LatticePlayerScenario.ENABLED || gulliverblocks.client.FramePredictionCheck.ENABLED
        //$$         || gulliverblocks.client.WaterShots.ENABLED)
        //$$         && LatticeGoldenImages.createWorld(minecraft, identifier)) ci.cancel();
        //#endif
    }
}
