package gulliverblocks.mixin;

import gulliverblocks.life.CubeSplit;
import net.minecraft.world.entity.Entity;
//#if MC >= 26.2
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
//#else
//$$ import net.minecraft.world.entity.monster.Slime;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dying slime's children appear at offsets of its size (round 13, D518, {@code GB/life/CubeSplit}). */
//#if MC >= 26.2
@Mixin(AbstractCubeMob.class)
//#else
//$$ @Mixin(Slime.class)
//#endif
public abstract class MixinCubeSplitR13L {
    @Inject(method = "remove", at = @At("HEAD"))
    private void gb$r13lSplitBegin(Entity.RemovalReason reason, CallbackInfo ci) {
        CubeSplit.begin((Entity) (Object) this);
    }

    @Inject(method = "remove", at = @At("RETURN"))
    private void gb$r13lSplitEnd(Entity.RemovalReason reason, CallbackInfo ci) {
        CubeSplit.end();
    }
}
