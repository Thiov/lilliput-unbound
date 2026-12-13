//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.lattice.LatticeLevel;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.world.entity.player.Player;
//$$ import net.minecraft.world.level.Level;
//$$ import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
//$$ import net.minecraft.world.level.entity.EntityTypeTest;
//$$ import net.minecraft.world.phys.AABB;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /** {@code MixinContainerOpenersCounterR5} before 1.20.5: the openers are counted within 5 blocks of the container. */
//$$ @Mixin(ContainerOpenersCounter.class)
//$$ public abstract class MixinContainerOpenersCounterClassicR5 {
//$$     @Shadow
//$$     protected abstract boolean isOwnContainer(Player player);
//$$
//$$     @Inject(method = "getOpenCount", at = @At("HEAD"), cancellable = true)
//$$     private void gb$r5LatticeOpeners(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
//$$         if (!(level instanceof LatticeLevel l)) return;
//$$         double s = Math.scalb(1.0D, l.lattice());
//$$         double x = l.toAbsX(pos.getX()) * s, y = l.geometry().toAbsY(pos.getY()) * s, z = l.toAbsZ(pos.getZ()) * s;
//$$         AABB box = new AABB(x, y, z, x + s, y + s, z + s).inflate(8.5D * Math.max(1.0D, s));
//$$         cir.setReturnValue(l.parent().getEntities(EntityTypeTest.forClass(Player.class), box, u -> !u.isSpectator() && isOwnContainer(u)).size());
//$$     }
//$$ }
//#endif
