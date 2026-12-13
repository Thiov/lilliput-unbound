//#if MC < 1.20.5
//$$ package gulliverblocks.mixin.client;
//$$
//$$ import gulliverblocks.client.ClientProjectiles;
//$$ import gulliverblocks.client.ScaledItems;
//$$ import gulliverblocks.client.ScaledThings;
//$$ import com.mojang.blaze3d.vertex.PoseStack;
//$$ import net.minecraft.client.renderer.MultiBufferSource;
//$$ import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.item.ItemEntity;
//$$ import net.minecraft.world.entity.projectile.FishingHook;
//$$ import net.minecraft.world.level.LevelReader;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
//$$
//$$ /** {@code MixinEntityRendererShadowClassic} before 1.20.5, where the dispatcher reads the renderer's shadow radius itself. */
//$$ @Mixin(EntityRenderDispatcher.class)
//$$ public abstract class MixinShadowSizeNbtClassic {
//$$     @ModifyArg(method = "render", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V"), index = 6)
//$$     private float gb$shadow(PoseStack pose, MultiBufferSource buffers, Entity entity, float weight, float partialTick, LevelReader level, float size) {
//$$         float s = ScaledThings.size(entity);
//$$         if (!(entity instanceof FishingHook)) s *= ClientProjectiles.renderScale(entity);
//$$         if (entity instanceof ItemEntity drop) s *= ScaledItems.dropSize(drop);
//$$         return size * s;
//$$     }
//$$ }
//#endif
