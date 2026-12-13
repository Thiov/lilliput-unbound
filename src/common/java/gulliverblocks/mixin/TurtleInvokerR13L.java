package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.turtle.Turtle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A turtle's home and egg (a field without a getter on 26.1.2 to 1.21.10, entity data before). */
@Mixin(Turtle.class)
public interface TurtleInvokerR13L {
    //#if MC >= 1.21.2
    @Accessor("homePos")
    BlockPos gb$r13lHome();
    //#else
    //$$ // entity data, not a field
    //$$ @Invoker("getHomePos")
    //$$ BlockPos gb$r13lHome();
    //#endif

    @Invoker("setHasEgg")
    void gb$r13lSetEgg(boolean egg);
}
