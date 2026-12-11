package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The block a hanging thing is attached to, and its box from it (D342, matter/Hanging). */
@Mixin(BlockAttachedEntity.class)
public interface BlockAttachedEntityAccessorR6E {
    @Accessor("pos")
    void gb$r6eSetAttachedPos(BlockPos pos);

    @Invoker("recalculateBoundingBox")
    void gb$r6eRecalculateBox();
}
