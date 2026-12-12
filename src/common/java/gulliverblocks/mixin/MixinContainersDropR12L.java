package gulliverblocks.mixin;

import gulliverblocks.matter.DropVelocity;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A container vehicle's contents spill at its size (round 12, D436): a 2x chest boat's 2x items pop at vanilla's x 2. */
@Mixin(Containers.class)
public abstract class MixinContainersDropR12L {
    @Inject(method = "dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/Container;)V", at = @At("HEAD"))
    private static void gb$r12lSpillBegin(Level level, Entity entity, Container container, CallbackInfo ci) {
        DropVelocity.begin(entity);
    }

    @Inject(method = "dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/Container;)V", at = @At("RETURN"))
    private static void gb$r12lSpillEnd(Level level, Entity entity, Container container, CallbackInfo ci) {
        DropVelocity.end();
    }
}
