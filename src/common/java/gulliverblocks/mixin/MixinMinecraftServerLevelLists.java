package gulliverblocks.mixin;

import gulliverblocks.compat.LevelLists;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/** Mods on the level deny list get the server's levels without lattice levels (DESIGN.md 17, compat/LevelLists). */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServerLevelLists {
    @Inject(method = "getAllLevels", at = @At("RETURN"), cancellable = true)
    private void gb$r4xLevelLists(CallbackInfoReturnable<Iterable<ServerLevel>> cir) {
        // Frames above LevelLists.callerDenied: this handler, getAllLevels, the caller.
        if (!LevelLists.callerDenied(2)) return;
        List<ServerLevel> visible = new ArrayList<>();
        for (ServerLevel l : cir.getReturnValue()) if (!(l instanceof LatticeLevel)) visible.add(l);
        cir.setReturnValue(visible);
    }
}
