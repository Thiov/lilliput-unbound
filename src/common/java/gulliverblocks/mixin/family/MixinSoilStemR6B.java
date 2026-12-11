package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A melon or pumpkin stem grows its fruit onto soil of another scale (D350). */
@Mixin(StemBlock.class)
public abstract class MixinSoilStemR6B {
    @Redirect(method = "randomTick", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bSoil(ServerLevel level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
