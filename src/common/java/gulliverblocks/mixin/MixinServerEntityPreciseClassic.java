//#if MC < 1.21.2
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.version.Precise;
//$$ import net.minecraft.server.level.ServerEntity;
//$$ import net.minecraft.world.entity.Entity;
//$$ import org.spongepowered.asm.mixin.Final;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.Constant;
//$$ import org.spongepowered.asm.mixin.injection.ModifyConstant;
//$$
//$$ /**
//$$  * Before 1.21.2: a thing whose watchers get its exact position (version/Precise, round 12 D440) is sent a teleport,
//$$  * which carries the exact position, at every update instead of a quantized move: its teleport delay never fits.
//$$  */
//$$ @Mixin(ServerEntity.class)
//$$ public abstract class MixinServerEntityPreciseClassic {
//$$     @Shadow
//$$     @Final
//$$     private Entity entity;
//$$
//$$     @ModifyConstant(method = "sendChanges", constant = @Constant(intValue = 400))
//$$     private int gb$r12bPreciseTeleports(int delay) {
//$$         return Precise.get(entity) ? -1 : delay;
//$$     }
//$$ }
//#endif
