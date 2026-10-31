package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeLevels;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Lattice levels live in the server's level map; these hooks create, register and hide them. */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer {
    @Inject(method = "createLevels", at = @At("TAIL"))
    private void gb$createLattices(CallbackInfo ci) {
        LatticeLevels.onLevelsCreated((MinecraftServer) (Object) this);
    }

    @Inject(method = "tickChildren", at = @At("HEAD"))
    private void gb$tickStart(BooleanSupplier haveTime, CallbackInfo ci) {
        LatticeLevels.onTickStart();
    }

    @Inject(method = "tickChildren", at = @At("TAIL"))
    private void gb$tickEnd(BooleanSupplier haveTime, CallbackInfo ci) {
        LatticeLevels.onTickEnd((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void gb$stopping(CallbackInfo ci) {
        LatticeLevels.onServerStopping();
    }

    @Inject(method = "stopServer", at = @At("TAIL"))
    private void gb$stopped(CallbackInfo ci) {
        LatticeLevels.onServerStopped();
    }

    /** Lattice levels are never dimensions to players or commands (DESIGN.md 5.1). */
    @Inject(method = "levelKeys", at = @At("RETURN"), cancellable = true)
    private void gb$hideLattices(CallbackInfoReturnable<Set<ResourceKey<Level>>> cir) {
        Set<ResourceKey<Level>> keys = cir.getReturnValue();
        if (keys.stream().noneMatch(LatticeLevels::isLatticeKey)) return;
        Set<ResourceKey<Level>> visible = new LinkedHashSet<>();
        for (ResourceKey<Level> k : keys) if (!LatticeLevels.isLatticeKey(k)) visible.add(k);
        cir.setReturnValue(visible);
    }
}
