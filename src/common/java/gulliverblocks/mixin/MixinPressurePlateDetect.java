package gulliverblocks.mixin;

import gulliverblocks.frame.EntityWindow;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

/**
 * A pressure plate counts the bodies on it as a detection query (P3 rest,
 * D145): in a lattice level it finds the bodies of that lattice, also on
 * the plate's scheduled re-check, which runs outside any Scale Frame, and
 * the bodies of other scales heavy enough for it (D403).
 */
@Mixin(BasePressurePlateBlock.class)
public abstract class MixinPressurePlateDetect {
    @Redirect(method = "getEntityCount", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static <T extends Entity> List<T> gb$p3cDetectOnPlate(Level level, Class<T> type, AABB box, Predicate<? super T> selector) {
        return EntityWindow.detectPlate(() -> level.getEntitiesOfClass(type, box, selector));
    }
}
