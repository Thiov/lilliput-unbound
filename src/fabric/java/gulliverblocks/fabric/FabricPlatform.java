package gulliverblocks.fabric;

import gulliverblocks.network.GBPayload;
import gulliverblocks.platform.Platform;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

public final class FabricPlatform implements Platform {
    @Override
    public String loaderName() {
        return "Fabric";
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public void fireLevelLoad(MinecraftServer server, ServerLevel level) {
        ServerLevelEvents.LOAD.invoker().onLevelLoad(server, level);
    }

    @Override
    public void sendToPlayer(ServerPlayer player, GBPayload payload) {
        //#if MC >= 1.20.5
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload);
        //#else
        //$$ if (canSend(player, payload)) ServerPlayNetworking.send(player, payload.type().id(), FabricNetworking.buffer(payload));
        //#endif
    }

    @Override
    public boolean canSend(ServerPlayer player, GBPayload payload) {
        //#if MC >= 1.20.5
        return ServerPlayNetworking.canSend(player, payload.type());
        //#else
        //$$ return player.connection != null && ServerPlayNetworking.canSend(player, payload.type().id());
        //#endif
    }
}
