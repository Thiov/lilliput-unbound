package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.SoulFireBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Plants, soul fire and bubble columns read what they stand on (or cling to) as the real block behind a marker (D350):
 * a 1/8 wheat on a normal farmland's top slice, a 1/8 sapling on normal grass, 1/8 sugar cane on normal sand, 1/8 nether
 * wart on normal soul sand; a normal sapling on a split cell whose top is all 1/8 dirt. */
@Mixin({VegetationBlock.class, SugarCaneBlock.class, CactusBlock.class, BambooStalkBlock.class, BambooSaplingBlock.class, MushroomBlock.class, CocoaBlock.class, SoulFireBlock.class, BubbleColumnBlock.class})
public abstract class MixinSoilSurvivalR6B {
    @Redirect(method = "canSurvive", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/LevelReader;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bSoil(LevelReader level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
