//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.frame.LatticePortals;
//$$ import gulliverblocks.version.classic.DimensionTransition;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.server.level.ServerLevel;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.level.portal.PortalInfo;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinNetherPortalLattice} before 1.21, where the entity finds its arrival point itself (D475). */
//$$ @Mixin(Entity.class)
//$$ public abstract class MixinEntityPortalClassic {
//$$     @Shadow
//$$     protected BlockPos portalEntrancePos;
//$$
//$$     @Inject(method = "findDimensionEntryPoint", at = @At("HEAD"), cancellable = true)
//$$     private void gb$p3cLatticeDestination(ServerLevel target, CallbackInfoReturnable<PortalInfo> cir) {
//$$         Entity self = (Entity) (Object) this;
//$$         if (portalEntrancePos == null || !(self.level() instanceof ServerLevel from)) return;
//$$         DimensionTransition t = LatticePortals.destination(from, self, portalEntrancePos);
//$$         if (t != null && t.newLevel() == target) cir.setReturnValue(t.info());
//$$     }
//$$ }
//#endif
