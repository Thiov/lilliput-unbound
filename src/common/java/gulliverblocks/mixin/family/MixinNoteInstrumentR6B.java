package gulliverblocks.mixin.family;

import gulliverblocks.family.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A note block takes its instrument from the block below (and a head above) of another scale (D350). */
@Mixin(NoteBlock.class)
public abstract class MixinNoteInstrumentR6B {
    //#if MC >= 1.21.2
    @Redirect(method = "setInstrument", at = @At(value = "INVOKE", 
            target = "Lnet/minecraft/world/level/LevelReader;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$r6bInstrument(LevelReader level, BlockPos pos) {
    //#else
    //$$ // before 1.21.2 the note block reads its neighbours through a LevelAccessor
    //$$ @Redirect(method = "setInstrument", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    //$$ private BlockState gb$r6bInstrument(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
    //#endif
        return Soil.read(level, pos);
    }
}
