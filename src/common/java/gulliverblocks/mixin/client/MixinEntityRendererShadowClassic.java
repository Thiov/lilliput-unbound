//#if MC < 1.21.2 && MC >= 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import gulliverblocks.client.ScaledItems;
//$$ import gulliverblocks.client.ScaledThings;
//$$ import net.minecraft.client.renderer.entity.EntityRenderer;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.item.ItemEntity;
//$$ import net.minecraft.world.entity.projectile.FishingHook;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** The shadow of a scaled thing, projectile or drop is that much smaller, before 1.21.2 (D260, D343, D345). */
//$$ @Mixin(EntityRenderer.class)
//$$ public abstract class MixinEntityRendererShadowClassic {
//$$     @Inject(method = "getShadowRadius", at = @At("RETURN"), cancellable = true)
//$$     private void gb$shadow(Entity entity, CallbackInfoReturnable<Float> cir) {
//$$         float s = ScaledThings.size(entity);
//$$         if (!(entity instanceof FishingHook)) s *= ClientProjectiles.renderScale(entity);
//$$         if (entity instanceof ItemEntity drop) s *= ScaledItems.dropSize(drop);
//$$         if (s != 1.0F) cir.setReturnValue(cir.getReturnValueF() * s);
//$$     }
//$$ }
//#endif
