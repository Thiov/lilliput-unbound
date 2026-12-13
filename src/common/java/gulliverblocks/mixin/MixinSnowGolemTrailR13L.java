package gulliverblocks.mixin;

import gulliverblocks.life.BlockGoals;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A snow golem of another size leaves snow of its lattice (round 13, D517): vanilla's loop starts with the snow state. */
@Mixin(SnowGolem.class)
public abstract class MixinSnowGolemTrailR13L {
    @Inject(method = "aiStep", cancellable = true, at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC, target = "Lnet/minecraft/world/level/block/Blocks;SNOW:Lnet/minecraft/world/level/block/Block;"))
    private void gb$r13lTrail(CallbackInfo ci) {
        if (BlockGoals.snowTrail((SnowGolem) (Object) this)) ci.cancel();
    }
}
