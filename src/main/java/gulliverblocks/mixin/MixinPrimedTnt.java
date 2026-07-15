package gulliverblocks.mixin;

import gulliverblocks.common.ScaledTnt;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives PrimedTnt a network-synced SCALE (so a scaled TNT renders + explodes at
 * its block size) and a setter for the otherwise-private explosionPower. The
 * scale is persisted so a mid-fuse world reload keeps the scaled blast/render.
 */
@Mixin(PrimedTnt.class)
public abstract class MixinPrimedTnt implements ScaledTnt {

    @Unique
    private static final EntityDataAccessor<Float> GB_SCALE =
            SynchedEntityData.defineId(PrimedTnt.class, EntityDataSerializers.FLOAT);

    @Accessor("explosionPower")
    public abstract void gulliverblocks$setExplosionPower(float power);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void gulliverblocks$defineScale(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(GB_SCALE, 1.0F);
    }

    @Override
    public float gulliverblocks$getScale() {
        return ((Entity) (Object) this).getEntityData().get(GB_SCALE);
    }

    @Override
    public void gulliverblocks$setScale(float scale) {
        ((Entity) (Object) this).getEntityData().set(GB_SCALE, scale);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void gulliverblocks$save(ValueOutput out, CallbackInfo ci) {
        out.putFloat("gulliverblocks_scale", gulliverblocks$getScale());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void gulliverblocks$load(ValueInput in, CallbackInfo ci) {
        gulliverblocks$setScale(in.getFloatOr("gulliverblocks_scale", 1.0F));
    }
}
