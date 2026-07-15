package gulliverblocks.mixin;

import gulliverblocks.common.ScaledTnt;
import gulliverblocks.common.TntSpawnContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * When a scaled TNT is ignited, the forwarded vanilla TntBlock spawns a normal
 * full-size PrimedTnt at the host corner. If a {@link TntSpawnContext} is active,
 * reposition it to the scaled block's centre and give it the block's scale
 * (synced for render) + a scaled explosion power, so an 8x TNT makes a big blast
 * and a 1/8x TNT a tiny one. One-shot per ignite.
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevelSpawnTnt {

    @Inject(method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"))
    private void gulliverblocks$scalePrimedTnt(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof PrimedTnt) || TntSpawnContext.peek() == null) return;
        TntSpawnContext.Ctx ctx = TntSpawnContext.consume();
        entity.setPos(ctx.center().x, ctx.center().y, ctx.center().z);
        entity.refreshDimensions();
        ScaledTnt tnt = (ScaledTnt) entity;
        tnt.gulliverblocks$setScale(ctx.scale());
        tnt.gulliverblocks$setExplosionPower(Mth.clamp(4.0F * ctx.scale(), 0.0F, 128.0F));
    }
}
