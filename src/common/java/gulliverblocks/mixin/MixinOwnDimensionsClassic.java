//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.EntityDimensions;
//$$ import net.minecraft.world.entity.Pose;
//$$ import net.minecraft.world.entity.decoration.ArmorStand;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** Players and armor stands answer their dimensions themselves before 1.20.5: scaled as every living body's (MixinLivingEntityFrame). */
//$$ @Mixin({Player.class, ArmorStand.class})
//$$ public abstract class MixinOwnDimensionsClassic {
//$$     @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
//$$     private void gb$frameDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
//$$         EntityDimensions d = ScaleFrame.bodyDimensions((Entity) (Object) this, cir.getReturnValue());
//$$         if (d != null) cir.setReturnValue(d);
//$$     }
//$$ }
//#endif
