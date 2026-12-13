package gulliverblocks.mixin;

import gulliverblocks.matter.Carry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Items entering a level during a body's action are carried at its scale when too big for it (D247). In one place,
 * in this order: what is born while parents breed is of their lattice (round 12, D434), the carry restamp, then a
 * new item's spawn speed from its final scale and its dropper's size (round 12, D436).
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelCarry {
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void gb$r5Carry(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ServerLevel level = (ServerLevel) (Object) this;
        gulliverblocks.life.Breeding.onAdd(level, entity);
        gulliverblocks.life.CubeSplit.onAdd(level, entity);
        Carry.onSpawn(level, entity);
        gulliverblocks.matter.DropVelocity.onAdd(level, entity);
    }
}
