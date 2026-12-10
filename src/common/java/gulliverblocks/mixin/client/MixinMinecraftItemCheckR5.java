package gulliverblocks.mixin.client;

import gulliverblocks.client.ItemCheck;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drives the round 5 item check (ItemCheck) once per client tick; nothing unless it is enabled. */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftItemCheckR5 {
    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$r5iItemCheckTick(CallbackInfo ci) {
        if (ItemCheck.ENABLED) ItemCheck.tick();
    }
}
