package gulliverblocks.mixin.client;

import gulliverblocks.client.ClientLattices;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client lattice levels tick with the client (light, block-entity tickers, meshing; DESIGN.md 14.1). */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftLattice {
    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$tickLattices(CallbackInfo ci) {
        ClientLattices.tick();
    }
}
