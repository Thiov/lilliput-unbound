package gulliverblocks.mixin;

import gulliverblocks.matter.FluidMatter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A lily pad or frogspawn placed by a finer body on coarser water (D425): vanilla aims at the top source and places in
 * the cell above it. On a coarse water source that cell is the source's surface film (D422), which belongs to the coarse
 * cell: the block goes above the film, on top of the coarse cell (where it went before D422).
 */
@Mixin(PlaceOnWaterBlockItem.class)
public abstract class MixinPlaceOnWaterR12W {
    @Redirect(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/BlockHitResult;withPosition(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult gb$r12wAboveTheFilm(BlockHitResult hit, BlockPos above, Level level, Player player, InteractionHand hand) {
        return hit.withPosition(FluidMatter.sourceFilm(level, above) ? above.above() : above);
    }
}
