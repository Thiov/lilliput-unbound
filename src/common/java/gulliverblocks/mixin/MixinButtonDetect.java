package gulliverblocks.mixin;

import gulliverblocks.frame.EntityWindow;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** A wooden button looks for the arrow stuck in it as a detection query (P3 rest, D145), also on its scheduled re-check. */
@Mixin(ButtonBlock.class)
public abstract class MixinButtonDetect {
    @Redirect(method = "checkPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private <T extends Entity> List<T> gb$p3cDetectInButton(Level level, Class<T> type, AABB box) {
        return EntityWindow.detect(() -> level.getEntitiesOfClass(type, box));
    }
}
