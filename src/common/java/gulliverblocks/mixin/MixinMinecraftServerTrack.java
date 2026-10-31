package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeChunkTracker;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** Lattice chunk tracking runs after every level ticked (DESIGN.md 15). */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServerTrack {
    @Inject(method = "tickChildren", at = @At("TAIL"))
    private void gb$trackLattices(BooleanSupplier haveTime, CallbackInfo ci) {
        LatticeChunkTracker.onTickEnd((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("TAIL"))
    private void gb$forgetViewers(CallbackInfo ci) {
        LatticeChunkTracker.onServerStopped();
    }
}
