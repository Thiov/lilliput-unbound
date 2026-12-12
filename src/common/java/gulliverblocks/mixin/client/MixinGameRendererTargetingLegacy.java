//#if MC < 26.1
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.LatticeTargeting;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.renderer.GameRenderer;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$
//$$ /** Before 26.1 the crosshair pick is the game renderer's (26.1+: Minecraft's, MixinMinecraftTargeting): the same refinement (9.1). */
//$$ @Mixin(GameRenderer.class)
//$$ public abstract class MixinGameRendererTargetingLegacy {
//$$     @Shadow
//$$     @Final
//$$     private Minecraft minecraft;
//$$
//$$     @Inject(method = "pick", at = @At("TAIL"))
//$$     private void gb$p4bLatticePickLegacy(float partialTicks, CallbackInfo ci) {
//$$         this.minecraft.hitResult = LatticeTargeting.refine(this.minecraft.hitResult, partialTicks);
//$$     }
//$$ }
//#endif
