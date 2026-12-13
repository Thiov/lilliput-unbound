//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.matter.Hanging;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.decoration.ItemFrame;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** An item frame sets its box itself before 1.20.5 ({@code MixinHangingEntityClassicR6E} for the other hanging things). */
//$$ @Mixin(ItemFrame.class)
//$$ public abstract class MixinItemFrameBoxClassicR6E {
//$$     @Inject(method = "recalculateBoundingBox", at = @At("RETURN"))
//$$     private void gb$r6eBoxToWorld(CallbackInfo ci) {
//$$         Hanging.toWorld((Entity) (Object) this);
//$$     }
//$$ }
//#endif
