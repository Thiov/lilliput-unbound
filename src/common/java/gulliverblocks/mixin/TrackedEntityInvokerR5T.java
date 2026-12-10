package gulliverblocks.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** {@code ChunkMap.TrackedEntity.updatePlayer}: pairs (or unpairs) one player with the tracked entity (R5 hands timing, D293). */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityInvokerR5T {
    @Invoker("updatePlayer")
    void gb$r5tUpdatePlayer(ServerPlayer player);
}
