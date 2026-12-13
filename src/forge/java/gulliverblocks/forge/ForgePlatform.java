package gulliverblocks.forge;

import gulliverblocks.network.GBPayload;
import gulliverblocks.platform.Platform;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.PacketDistributor;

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
        //#if MC >= 26.1
        return ModList.isLoaded(modId);
        //#else
        //$$ return ModList.get().isLoaded(modId);
        //#endif
    }

    @Override
    public void fireLevelLoad(MinecraftServer server, ServerLevel level) {
        //#if MC >= 1.21.2
        LevelEvent.Load.BUS.post(new LevelEvent.Load(level));
        //#else
        //$$ net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new LevelEvent.Load(level));
        //#endif
    }

    @Override
    public void sendToPlayer(ServerPlayer player, GBPayload payload) {
        if (canSend(player, payload)) ForgeNetworking.CHANNEL.send(payload, PacketDistributor.PLAYER.with(player));
    }

    @Override
    public boolean canSend(ServerPlayer player, GBPayload payload) {
        return ForgeNetworking.CHANNEL.isRemotePresent(player.connection.getConnection());
    }
}
