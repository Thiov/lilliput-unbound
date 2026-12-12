//#if MC < 1.21.2
//$$ package gulliverblocks.mixin.family;
//$$
//$$ import gulliverblocks.family.Contact;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.level.block.AbstractCauldronBlock;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.phys.AABB;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * Before 1.21.5 a cauldron tests whether a body is in its content by the body's coordinates: across scales (D385)
//$$  * the body's box in the cauldron's units, which Contact.inside hands over for the call.
//$$  */
//$$ @Mixin(AbstractCauldronBlock.class)
//$$ public abstract class MixinCauldronContentClassic {
//$$     @Shadow
//$$     protected abstract double getContentHeight(BlockState state);
//$$
//$$     @Inject(method = "isEntityInsideContent", at = @At("HEAD"), cancellable = true)
//$$     private void gb$contentAcrossScales(BlockState state, BlockPos pos, Entity entity, CallbackInfoReturnable<Boolean> cir) {
//$$         AABB box = Contact.insideBox();
//$$         if (box != null) cir.setReturnValue(box.minY < pos.getY() + getContentHeight(state) && box.maxY > pos.getY() + 0.25D);
//$$     }
//$$ }
//#endif
