//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.ScaleFrame;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.EntityDimensions;
//$$ import net.minecraft.world.entity.animal.camel.Camel;
//$$ import net.minecraft.world.entity.animal.goat.Goat;
//$$ import net.minecraft.world.entity.animal.sniffer.Sniffer;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** The sitting camel, leaping goat and digging sniffer have dimensions of their own before 1.20.5 (every other pose asks the living body's). */
//$$ @Mixin({Camel.class, Goat.class, Sniffer.class})
//$$ public abstract class MixinPoseDimensionsClassic {
//$$     @Redirect(method = "getDimensions", at = @At(value = "INVOKE",
//$$             target = "Lnet/minecraft/world/entity/EntityDimensions;scale(F)Lnet/minecraft/world/entity/EntityDimensions;"))
//$$     private EntityDimensions gb$frameDimensions(EntityDimensions pose, float scale) {
//$$         EntityDimensions own = pose.scale(scale), d = ScaleFrame.bodyDimensions((Entity) (Object) this, own);
//$$         return d == null ? own : d;
//$$     }
//$$ }
//#endif
