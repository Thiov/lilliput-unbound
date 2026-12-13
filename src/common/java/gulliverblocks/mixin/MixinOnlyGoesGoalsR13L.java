package gulliverblocks.mixin;

import gulliverblocks.family.Soil;
import gulliverblocks.life.BlockGoals;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.CatLieOnBlockGoal;
import net.minecraft.world.entity.ai.goal.CatSitOnBlockGoal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Goals that only go to a block (cats to chests and beds, striders to lava, turtles to water) know a coarser block by its
 * slice (round 13, D517): a 1/8 cat sits on a normal chest, a 1/8 strider finds the normal lava lake.
 */
@Mixin(value = {CatSitOnBlockGoal.class, CatLieOnBlockGoal.class}, targets = {"net.minecraft.world.entity.monster.Strider$StriderGoToLavaGoal", "net.minecraft.world.entity.animal.turtle.Turtle$TurtleGoToWaterGoal"})
public abstract class MixinOnlyGoesGoalsR13L implements BlockGoals.OnlyGoes {
    @Redirect(method = "isValidTarget", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/level/LevelReader;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r13lSeen(LevelReader level, BlockPos pos) {
        return Soil.read(level, pos);
    }
}
