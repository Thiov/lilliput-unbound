package gulliverblocks.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's "is my bed still there" check, for the P4 self-test (beds in lattices, DESIGN.md 9.5). */
@Mixin(LivingEntity.class)
public interface LivingEntityBedAccessor {
    @Invoker("checkBedExists")
    boolean gb$p4bCheckBedExists();
}
