package gulliverblocks.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.turtle.Turtle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A turtle's home and egg (private or package-private in some versions). */
@Mixin(Turtle.class)
public interface TurtleInvokerR13L {
    @Invoker("getHomePos")
    BlockPos gb$r13lHome();

    @Invoker("setHasEgg")
    void gb$r13lSetEgg(boolean egg);
}
