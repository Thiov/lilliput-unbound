package gulliverblocks.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Re-homing an exported entity that holds no level-bound state (DESIGN.md 8.1). */
@Mixin(Entity.class)
public interface EntityAccessor {
    @Invoker("setLevel")
    void gb$exportSetLevel(Level level);
}
