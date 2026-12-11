package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A lattice beacon gives its effects to the world's players in its range, in its own blocks; every size (D352). */
@Mixin(BeaconBlockEntity.class)
public abstract class MixinBeaconSightR6B {
    @Inject(method = "applyEffects", at = @At("HEAD"))
    private static void gb$r6bLook(Level level, BlockPos pos, int levels, Holder<MobEffect> primary, Holder<MobEffect> secondary, CallbackInfo ci) {
        Sight.open(level, Sight.ANY);
    }

    @Inject(method = "applyEffects", at = @At("RETURN"))
    private static void gb$r6bDone(Level level, BlockPos pos, int levels, Holder<MobEffect> primary, Holder<MobEffect> secondary, CallbackInfo ci) {
        Sight.close(level);
    }
}
