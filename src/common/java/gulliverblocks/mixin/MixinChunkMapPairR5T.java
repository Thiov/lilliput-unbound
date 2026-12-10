package gulliverblocks.mixin;

import gulliverblocks.frame.ScaleFrame;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * An entity that enters the world while a player is framed is shown to that
 * player too (R5 hands timing, D293). Vanilla pairs a new entity with the
 * players in range at once, by their positions. The player breaking a
 * lattice block is framed in the block's lattice at that moment
 * ({@code Hands.framed}), so its position is a lattice level's: out of
 * range. Everyone else saw the drop with the break; the one who broke the
 * block saw it only when the tracker next looked at the pair (the drop or
 * the player crossing into another 16-block section).
 *
 * The pairing is evaluated once more for that player at the end of the
 * tracker's tick, after the entities' first position packets: paired
 * earlier, the client got vanilla's "no movement" packet of a new entity
 * a tick or two after it had begun moving the drop itself, and the drop
 * hopped, snapped back to where it started and hopped again.
 */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMapPairR5T {
    @Shadow
    @Final
    private Int2ObjectMap<?> entityMap;

    @Shadow
    @Final
    private ServerLevel level;

    /** Entities added while a player was framed, and that player. */
    @Unique
    private final List<Entity> gb$r5tAdded = new ArrayList<>();
    @Unique
    private final List<ServerPlayer> gb$r5tFramed = new ArrayList<>();

    /**
     * The framed player is left out of the first pairing even where its lattice position happens to be in range
     * (coarse lattices), so it is always paired the same way, at the end of the tracker's tick.
     */
    @ModifyArg(method = "addEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;updatePlayers(Ljava/util/List;)V"))
    private List<ServerPlayer> gb$r5tNotTheFramedPlayer(List<ServerPlayer> players) {
        if (!(ScaleFrame.framedBody() instanceof ServerPlayer p) || !players.contains(p)) return players;
        List<ServerPlayer> others = new ArrayList<>(players);
        others.remove(p);
        return others;
    }

    @Inject(method = "addEntity", at = @At("TAIL"))
    private void gb$r5tNoteFramedPlayer(Entity entity, CallbackInfo ci) {
        if (!(ScaleFrame.framedBody() instanceof ServerPlayer p) || p == entity) return;
        this.gb$r5tAdded.add(entity);
        this.gb$r5tFramed.add(p);
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void gb$r5tPairFramedPlayers(CallbackInfo ci) {
        if (this.gb$r5tAdded.isEmpty()) return;
        for (int i = 0; i < this.gb$r5tAdded.size(); i++) {
            Entity entity = this.gb$r5tAdded.get(i);
            ServerPlayer p = this.gb$r5tFramed.get(i);
            Object tracked = this.entityMap.get(entity.getId());
            if (tracked != null && !entity.isRemoved() && !p.isRemoved() && p.level() == this.level && ScaleFrame.activeFrame(p) == null)
                ((TrackedEntityInvokerR5T) tracked).gb$r5tUpdatePlayer(p);
        }
        this.gb$r5tAdded.clear();
        this.gb$r5tFramed.clear();
    }
}
