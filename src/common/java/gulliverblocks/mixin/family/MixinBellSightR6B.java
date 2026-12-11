package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A lattice bell alerts the world's villagers and shows the world's raiders, within its own 32 and 48 blocks
 * (D352): a 1/8 bell is heard 4 world blocks away, a normal raider 6 blocks from it glows.
 */
@Mixin(BellBlockEntity.class)
public abstract class MixinBellSightR6B {
    @Inject(method = "updateEntities", at = @At("HEAD"))
    private void gb$r6bLook(CallbackInfo ci) {
        Sight.open(((BlockEntity) (Object) this).getLevel(), Sight.ANY);
    }

    @Inject(method = "updateEntities", at = @At("RETURN"))
    private void gb$r6bDone(CallbackInfo ci) {
        Sight.close(((BlockEntity) (Object) this).getLevel());
    }

    @Inject(method = "serverTick", at = @At("HEAD"))
    private static void gb$r6bTick(Level level, BlockPos pos, BlockState state, BellBlockEntity entity, CallbackInfo ci) {
        Sight.open(level, Sight.ANY);
    }

    @Inject(method = "serverTick", at = @At("RETURN"))
    private static void gb$r6bTicked(Level level, BlockPos pos, BlockState state, BellBlockEntity entity, CallbackInfo ci) {
        Sight.close(level);
    }

    @Redirect(method = "updateEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 gb$r6bHeard(LivingEntity e) {
        return Sight.position(e);
    }

    @Redirect(method = {"areRaidersNearby", "isRaiderWithinRange"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;position()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 gb$r6bRaider(LivingEntity e) {
        return Sight.position(e);
    }
}
