package gulliverblocks.mixin;

import gulliverblocks.frame.EntityWindow;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** A tripwire's scheduled re-check looks for the bodies in it as a detection query (P3 rest, D145). */
@Mixin(TripWireBlock.class)
public abstract class MixinTripWireDetect {
    @Redirect(method = "checkPressed(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> gb$p3cDetectInWire(Level level, Entity except, AABB box) {
        return EntityWindow.detect(() -> level.getEntities(except, box));
    }
}
