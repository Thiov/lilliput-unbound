package gulliverblocks.mixin;

import gulliverblocks.lattice.LatticeEffects;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A game event of the world is heard in the lattice levels holding its position too (D328): lattice sculk sensors hear the world. */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelEffectsR6 {
    @Inject(method = "gameEvent(Lnet/minecraft/core/Holder;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V",
            at = @At("TAIL"))
    private void gb$r6GameEventToLattices(Holder<GameEvent> event, Vec3 pos, GameEvent.Context context, CallbackInfo ci) {
        LatticeEffects.gameEventToLattices((ServerLevel) (Object) this, event, pos, context);
    }
}
