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

    @ModifyVariable(method = "restituteMovementAfterCollisions", at = @At("HEAD"), argsOnly = true)
    private BlockState gb$r8bBounce(BlockState effectState) {
        return Contact.bounce((Entity) (Object) this, effectState);
    }
}
