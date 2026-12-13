//#if MC < 1.20.5
//$$ package gulliverblocks.mixin;
//$$
//$$ import gulliverblocks.matter.EntityItems;
//$$ import gulliverblocks.matter.Hanging;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.Direction;
//$$ import net.minecraft.world.entity.Entity;
//$$ import net.minecraft.world.entity.decoration.HangingEntity;
//$$ import net.minecraft.world.level.block.DiodeBlock;
//$$ import net.minecraft.world.level.block.state.BlockState;
//$$ import net.minecraft.world.phys.AABB;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Shadow;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.Inject;
//$$ import org.spongepowered.asm.mixin.injection.Redirect;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$$
//$$ /**
//$$  * {@code MixinHangingEntityR6E} before 1.20.5, whose wall check walks the blocks behind the entity's own block by its size in
//$$  * blocks: a scaled one asks the blocks its (scaled) box hangs on, as the newer versions' support box does (D341).
//$$  */
//$$ @Mixin(HangingEntity.class)
//$$ public abstract class MixinHangingEntityClassicR6E {
//$$     @Shadow
//$$     protected Direction direction;
//$$
//$$     @Inject(method = "recalculateBoundingBox", at = @At("RETURN"))
//$$     private void gb$r6eBoxToWorld(CallbackInfo ci) {
//$$         Hanging.toWorld((Entity) (Object) this);
//$$     }
//$$
//$$     /** The newer versions' HangingEntity.calculateSupportBox: the box half a block into the wall. */
//$$     @Unique
//$$     private AABB gb$supportBox() {
//$$         return ((Entity) (Object) this).getBoundingBox().move(direction.getStepX() * -0.5D, 0.0D, direction.getStepZ() * -0.5D).deflate(1.0E-7D);
//$$     }
//$$
//$$     @Inject(method = "survives", at = @At("HEAD"), cancellable = true)
//$$     private void gb$r6eMarkerSupport(CallbackInfoReturnable<Boolean> cir) {
//$$         HangingEntity self = (HangingEntity) (Object) this;
//$$         AABB wall = gb$supportBox();
//$$         Hanging.markersSupport(self.level(), wall, self);
//$$         if (EntityItems.home(self) == 0) return;
//$$         if (!self.level().noCollision(self)) {
//$$             cir.setReturnValue(false);
//$$             return;
//$$         }
//$$         boolean held = BlockPos.betweenClosedStream(wall).allMatch(p -> {
//$$             BlockState state = self.level().getBlockState(p);
//$$             return state.isSolid() || DiodeBlock.isDiode(state);
//$$         }) || Hanging.markersSupported();
//$$         cir.setReturnValue(held && self.level().getEntities(self, self.getBoundingBox(), e -> e instanceof HangingEntity).isEmpty());
//$$     }
//$$
//$$     /** Vanilla's wall check reads the blocks one by one; the markers of a scaled wall count as the blocks they stand for. */
//$$     @Redirect(method = "survives", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isSolid()Z"))
//$$     private boolean gb$r6eMarkerWall(BlockState state) {
//$$         return state.isSolid() || Hanging.markersSupported();
//$$     }
//$$ }
//#endif
