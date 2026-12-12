package gulliverblocks.mixin.family;

import gulliverblocks.family.Contact;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Landing on and bouncing off blocks of another scale (D385): vanilla asks the block 0.2 below the feet, the normal
 * floor under a 1/8 slime layer. The landing's {@code fallOn} is the block's under the sole; slime of another scale
 * slows a body walking on it and bounces it (surfaces, D45: both sides, the client predicts its player).
 */
@Mixin(Entity.class)
public abstract class MixinEntityContactR8B {
    @Shadow
    public abstract boolean onGround();

    //#if MC >= 1.21.2
    @Shadow
    protected abstract boolean isAffectedByBlocks();

    @Redirect(method = "checkFallDamage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;fallOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;D)V"))
    private void gb$r8bLand(Block block, Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        Contact.land(block, level, state, pos, entity, fallDistance);
    }

    @Inject(method = "applyEffectsFromBlocks(Ljava/util/List;)V", at = @At("HEAD"))
    private void gb$r8bSlimeStep(List<?> movements, CallbackInfo ci) {
        if (isAffectedByBlocks() && onGround()) Contact.slimeStep((Entity) (Object) this);
    }
    //#else
    //$$ @Redirect(method = "checkFallDamage", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/block/Block;fallOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;F)V"))
    //$$ private void gb$r8bLand(Block block, Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
    //$$     Contact.land(block, level, state, pos, entity, fallDistance);
    //$$ }
    //$$
    //$$ @Inject(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tryCheckInsideBlocks()V"))
    //$$ private void gb$r8bSlimeStep(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 movement, CallbackInfo ci) {
    //$$     if (!((Entity) (Object) this).isRemoved() && onGround()) Contact.slimeStep((Entity) (Object) this);
    //$$ }
    //#endif

    //#if MC >= 26.2
    @ModifyVariable(method = "restituteMovementAfterCollisions", at = @At("HEAD"), argsOnly = true)
    private BlockState gb$r8bBounce(BlockState effectState) {
        return Contact.bounce((Entity) (Object) this, effectState);
    }
    //#else
    //$$ /** Before 26.2 the bounce is the landing block's {@code updateEntityMovementAfterFallOn}: the sole's block's (D415). */
    //$$ @Redirect(method = "move", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/level/block/Block;updateEntityMovementAfterFallOn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;)V"))
    //$$ private void gb$r8bBounce(Block block, net.minecraft.world.level.BlockGetter level, Entity entity) {
    //$$     BlockState sole = Contact.bounce(entity, null);
    //$$     (sole == null ? block : sole.getBlock()).updateEntityMovementAfterFallOn(level, entity);
    //$$ }
    //#endif
}
