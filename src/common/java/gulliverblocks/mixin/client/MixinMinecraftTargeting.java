package gulliverblocks.mixin.client;

import gulliverblocks.client.LatticeHandsClient;
import gulliverblocks.client.LatticeTargeting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client targeting through lattices (DESIGN.md 9.1): after vanilla's pick
 * the crosshair hit is the nearest of vanilla's and every lattice level's.
 * Vanilla's attack code asks the world "is there a block at the hit
 * position" before it mines; for a lattice hit the answer is the lattice
 * block.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraftTargeting {
    @Shadow
    public @Nullable HitResult hitResult;

    //#if MC >= 26.1
    @Inject(method = "pick", at = @At("TAIL"))
    private void gb$p4bLatticePick(float partialTicks, CallbackInfo ci) {
        this.hitResult = LatticeTargeting.refine(this.hitResult, partialTicks);
    }
    //#endif

    @Redirect(method = {"startAttack", "continueAttack"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState gb$p4bAttackState(ClientLevel level, BlockPos pos) {
        return LatticeTargeting.attackState(level, pos, this.hitResult);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void gb$p4bTickHands(CallbackInfo ci) {
        LatticeHandsClient.tick();
    }
    //#if MC < 1.21.2
    //$$
    //$$ /** Pick block on a lattice hit before 1.21.4 (the client's own pick): the hit's position is a lattice position, not a world block. */
    //$$ @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$p4bPickItem(CallbackInfo ci) {
    //$$     if (this.hitResult instanceof gulliverblocks.hands.LatticeBlockHitResult) ci.cancel();
    //$$ }
    //#endif
}
