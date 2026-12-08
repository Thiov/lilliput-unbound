package gulliverblocks.mixin;

import gulliverblocks.life.FrameBehaviors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.sensing.SecondaryPoiSensor;
import net.minecraft.world.entity.ai.sensing.Sensor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The POI bridge for sensors about blocks (round 4, D192): a framed
 * villager's secondary job sites (a farmer's farmland) are looked for in its
 * frame, in the lattice level, so the memory holds positions of that level
 * like its job site does (D136). The call is repeated inside the frame;
 * there the level is the lattice level, which lets it through.
 */
@Mixin(SecondaryPoiSensor.class)
public abstract class MixinSensorR4Life {
    @Shadow
    protected abstract void doTick(ServerLevel level, net.minecraft.world.entity.npc.villager.Villager body);

    @Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/villager/Villager;)V", at = @At("HEAD"), cancellable = true)
    private void gb$r4lSenseInFrame(ServerLevel level, net.minecraft.world.entity.npc.villager.Villager body, CallbackInfo ci) {
        if (!FrameBehaviors.framedBody(level, body)) return;
        FrameBehaviors.inFrame(level, body, l -> {
            if (l != level) {
                doTick(l, body);
                ci.cancel();
            }
            return null;
        });
    }
}
