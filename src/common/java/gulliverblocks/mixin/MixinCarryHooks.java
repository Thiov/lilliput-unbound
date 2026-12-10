package gulliverblocks.mixin;

import gulliverblocks.matter.Carry;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player breaking a block of the world (vanilla's path): its drops are carried at the player's scale when too big (D247). */
@Mixin(ServerPlayerGameMode.class)
public abstract class MixinCarryHooks {
    @Shadow
    @Final
    protected ServerPlayer player;

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void gb$r5CarryBegin(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Carry.begin(this.player);
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void gb$r5CarryEnd(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Carry.end();
    }
}
