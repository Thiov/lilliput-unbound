package gulliverblocks.mixin;

import gulliverblocks.matter.PistonMatter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** The structure of a real push hands its split cells to PistonMatter (DESIGN.md 12.5). */
@Mixin(PistonStructureResolver.class)
public abstract class MixinPistonStructureResolver {
    @Shadow
    @Final
    private Level level;
    @Shadow
    @Final
    private BlockPos pistonPos;
    @Shadow
    @Final
    private Direction pushDirection;
    @Shadow
    @Final
    private List<BlockPos> toPush;

    @Inject(method = "resolve", at = @At("RETURN"))
    private void gb$takeSplits(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) PistonMatter.takeSplits(level, pistonPos, toPush, pushDirection);
    }
}
