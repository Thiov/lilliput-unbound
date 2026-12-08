package gulliverblocks.mixin;

import gulliverblocks.life.FramePaths;
import net.minecraft.world.level.pathfinder.Path;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A path searched in a mob's frame remembers its frame (P7): its nodes are frame coordinates. */
@Mixin(Path.class)
public abstract class MixinPathP7 implements FramePaths.Framed {
    @Unique
    private FramePaths.@Nullable FramedPath gb$p7bFrame;

    @Override
    public FramePaths.@Nullable FramedPath gb$p7bFramed() {
        return gb$p7bFrame;
    }

    @Override
    public void gb$p7bSetFramed(FramePaths.FramedPath path) {
        gb$p7bFrame = path;
    }
}
