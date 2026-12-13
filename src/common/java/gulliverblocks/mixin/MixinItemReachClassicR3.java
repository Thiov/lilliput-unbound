//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.matter.ItemUse;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.item.Item;
//$$ import net.minecraft.world.level.ClipContext;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$
//$$ /** {@code MixinPlayerReachR3} before 1.20.5, where an aiming item measures its ray itself: frame blocks inside ItemUse. */
//$$ @Mixin(Item.class)
//$$ public abstract class MixinItemReachClassicR3 {
//$$     @Redirect(method = "getPlayerPOVHitResult", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"))
//$$     private static Vec3 gb$r3mReach(Vec3 eye, double x, double y, double z, Level level, Player player, ClipContext.Fluid fluid) {
//$$         double f = ItemUse.reach(player, 1.0D);
//$$         return eye.add(x * f, y * f, z * f);
//$$     }
//$$ }
//#endif
