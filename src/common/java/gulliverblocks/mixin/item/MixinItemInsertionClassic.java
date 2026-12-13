//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.item;
//$$
//$$ import gulliverblocks.family.Insertion;
//$$ import gulliverblocks.item.Boundary;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.InteractionResult;
//$$ import net.minecraft.world.item.ItemStack;
//$$ import net.minecraft.world.item.context.UseOnContext;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.JukeboxBlock;
//$$ import net.minecraft.world.level.block.LecternBlock;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** Discs and books put themselves into jukeboxes and lecterns before 1.20.5: refused across scales there too (D365, D472). */
//$$ @Mixin(ItemStack.class)
//$$ public abstract class MixinItemInsertionClassic {
//$$     @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
//$$     private void gb$r7bInsertion(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
//$$         Level level = context.getLevel();
//$$         BlockPos pos = context.getClickedPos();
//$$         BlockState state = level.getBlockState(pos);
//$$         ItemStack self = (ItemStack) (Object) this;
//$$         if (!(state.getBlock() instanceof JukeboxBlock && self.getItem() instanceof net.minecraft.world.item.RecordItem)
//$$                 && !(state.getBlock() instanceof LecternBlock && self.is(net.minecraft.tags.ItemTags.LECTERN_BOOKS))) return;
//$$         if (Insertion.refuses(state, self, Boundary.latticeOf(level), context.getPlayer())) cir.setReturnValue(InteractionResult.PASS);
//$$     }
//$$ }
//#endif
