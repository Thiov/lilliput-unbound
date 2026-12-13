package gulliverblocks.mixin.client;

import gulliverblocks.client.ItemCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.quickplay.QuickPlay;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The round 5 item check (ItemCheck) starts with {@code --quickPlaySingleplayer
 * itemcheck}; the world is created when it doesn't exist yet. Does nothing
 * unless {@code -Dlilliput_unbound.itemcheck=true}.
 */
@Mixin(QuickPlay.class)
public abstract class MixinQuickPlayItemCheckR5 {
    @Inject(method = "joinSingleplayerWorld", at = @At("HEAD"), cancellable = true)
    private static void gb$r5iCreateWorld(Minecraft minecraft, @Nullable String identifier, CallbackInfo ci) {
        if (ItemCheck.ENABLED && ItemCheck.createWorld(minecraft, identifier)) ci.cancel();
    }
}
