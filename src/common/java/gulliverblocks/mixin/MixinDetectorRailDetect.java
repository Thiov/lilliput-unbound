package gulliverblocks.mixin;

import gulliverblocks.frame.EntityWindow;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

/** A detector rail looks for the minecarts on it as a detection query (P3 rest, D145), also on its scheduled re-check and for comparators. */
@Mixin(DetectorRailBlock.class)
public abstract class MixinDetectorRailDetect {
    @Redirect(method = "getInteractingMinecartOfType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private <T extends Entity> List<T> gb$p3cDetectOnRail(Level level, Class<T> type, AABB box, Predicate<? super T> selector) {
        return EntityWindow.detect(() -> level.getEntitiesOfClass(type, box, selector));
    }
}
