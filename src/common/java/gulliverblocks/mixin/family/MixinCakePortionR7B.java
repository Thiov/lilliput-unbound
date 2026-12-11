package gulliverblocks.mixin.family;

import gulliverblocks.family.Insertion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A slice of a cake of another scale feeds by the portion law (10.3, D367). */
@Mixin(CakeBlock.class)
public abstract class MixinCakePortionR7B {
    @Redirect(method = "eat", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(IF)V"))
    private static void gb$r7bSlice(FoodData food, int nutrition, float modifier, LevelAccessor level, BlockPos pos, BlockState state, Player player) {
        Insertion.cakeBite(food, nutrition, modifier, level, player);
    }
}
