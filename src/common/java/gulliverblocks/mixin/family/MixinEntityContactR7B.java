package gulliverblocks.mixin.family;

import gulliverblocks.family.Contact;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Stepping on and landing on blocks of another scale (D368): vanilla asks only the block 0.2 below the feet, which is
 * the normal floor under a 1/8 magma or farmland; the marker cells right under the sole forward instead.
 */
@Mixin(Entity.class)
public abstract class MixinEntityContactR7B {
    @Shadow
    public abstract Level level();

    @Shadow
    public abstract boolean onGround();

    @Shadow
    public abstract boolean isInWater();

    //#if MC >= 1.21.2
    @Shadow
    protected abstract boolean isAffectedByBlocks();

    @Shadow
    public double fallDistance;

    @Inject(method = "applyEffectsFromBlocks(Ljava/util/List;)V", at = @At("HEAD"))
    private void gb$r7bStepOn(List<?> movements, CallbackInfo ci) {
        if (!level().isClientSide() && isAffectedByBlocks() && onGround()) Contact.stepOn((Entity) (Object) this);
    }
    //#else
    //$$ @Shadow
    //$$ public float fallDistance;
    //$$
    //$$ // before 1.21.5 the block effects are the move's: its contact check, after vanilla's own step
    //$$ @Inject(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tryCheckInsideBlocks()V"))
    //$$ private void gb$r7bStepOn(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 movement, CallbackInfo ci) {
    //$$     if (!level().isClientSide() && !((Entity) (Object) this).isRemoved() && onGround()) Contact.stepOn((Entity) (Object) this);
    //$$ }
    //#endif

    @Inject(method = "checkFallDamage", at = @At("HEAD"))
    private void gb$r7bFallOn(double ya, boolean onGround, BlockState onState, BlockPos pos, CallbackInfo ci) {
        if (!onGround || level().isClientSide()) return;
        //#if MC >= 1.21.2
        double fd = fallDistance + (!isInWater() && ya < 0.0D ? -ya : 0.0D);
        //#else
        //$$ double fd = fallDistance; // before 1.21.2 the landing move's own drop doesn't count (vanilla's checkFallDamage)
        //#endif
        if (fd > 0.0D) Contact.fallOn((Entity) (Object) this, fd);
    }
}
