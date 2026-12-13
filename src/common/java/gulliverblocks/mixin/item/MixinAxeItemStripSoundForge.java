//#if FORGE && MC >= 1.20.5 && MC < 1.21.2
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.lattice.LatticeLevel;
//$$ import net.minecraft.sounds.SoundEvents;
//$$ import net.minecraft.sounds.SoundSource;
//$$ import net.minecraft.world.item.AxeItem;
//$$ import net.minecraft.world.item.context.UseOnContext;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraftforge.common.ToolAction;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /**
//$$  * Forge 52's axe takes a log's stripped state from the block before vanilla's code that also plays the sound, so
//$$  * stripping is silent there (later Forge versions play it again). A lattice's log is stripped as in vanilla (D324):
//$$  * its sound is played where vanilla plays it. Blocks of the world are left as Forge has them (D490).
//$$  */
//$$ @Mixin(AxeItem.class)
//$$ public abstract class MixinAxeItemStripSoundForge {
//$$     @Redirect(method = "useOn", at = @At(value = "INVOKE",
//$$             // loader patch
//$$             target = "Lnet/minecraft/world/level/block/state/BlockState;getToolModifiedState(Lnet/minecraft/world/item/context/UseOnContext;Lnet/minecraftforge/common/ToolAction;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
//$$     private BlockState gb$stripSound(BlockState state, UseOnContext context, ToolAction action, boolean simulate) {
//$$         BlockState stripped = state.getToolModifiedState(context, action, simulate);
//$$         if (stripped != null && context.getLevel() instanceof LatticeLevel level)
//$$             level.playSound(context.getPlayer(), context.getClickedPos(), SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1.0F, 1.0F);
//$$         return stripped;
//$$     }
//$$ }
//#endif
