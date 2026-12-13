package gulliverblocks.forge;

import gulliverblocks.network.GBPayload;
import gulliverblocks.platform.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;

public final class ForgePlatform implements Platform {
    @Override
    public String loaderName() {
        return "Forge";
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public void fireLevelLoad(MinecraftServer server, ServerLevel level) {
        MinecraftForge.EVENT_BUS.post(new LevelEvent.Load(level));
    }

    @Override
    public void sendToPlayer(ServerPlayer player, GBPayload payload) {
        if (canSend(player, payload)) ForgeNetworking.toPlayer(player, payload);
    }

    @Override
    public boolean canSend(ServerPlayer player, GBPayload payload) {
        return player.connection != null && ForgeNetworking.present(player.connection.connection);
    }
}
