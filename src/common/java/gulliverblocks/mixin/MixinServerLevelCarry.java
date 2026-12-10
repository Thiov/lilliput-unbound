package gulliverblocks.mixin;

import gulliverblocks.matter.Carry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Items entering a level during a body's action are carried at its scale when too big for it (D247). */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelCarry {
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void gb$r5Carry(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        Carry.onSpawn((ServerLevel) (Object) this, entity);
    }
}
