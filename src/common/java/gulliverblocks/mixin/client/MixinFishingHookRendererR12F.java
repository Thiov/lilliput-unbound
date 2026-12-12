//#if MC >= 1.21.2
package gulliverblocks.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gulliverblocks.client.ClientProjectiles;
import gulliverblocks.client.ItemCheck;
import gulliverblocks.client.ScaledFishingLine;
import gulliverblocks.client.ScaledItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The fishing line of a scaled rod starts at the tip of the rod as it is drawn (round 12, owner's play-test finding,
 * D442; R12-fishline.md). Vanilla's start is made for its own rod; the rod is drawn at another size about the point
 * the hand holds it at (D285), so the start is moved the same way about the same point ({@link ScaledFishingLine}),
 * by what this mod adds to the look the rod has anyway ({@link ScaledItems#onLook}). Inside vanilla's computation:
 * Gulliver maps the finished point to the holder's size afterwards (its #37 fishing line), so the body's part stays
 * Gulliver's and the rod's part is this mod's, and neither is applied twice (D443). The other end is tied to the
 * bobber at its size (D444). The item check reads the line's start.
 */
@Mixin(FishingHookRenderer.class)
public abstract class MixinFishingHookRendererR12F {
    /** This call's shifts: third person (world x, y, z), first person (screen across, up). */
    @Unique
    private double[] gb$r12fThird = new double[3], gb$r12fFirst = new double[2];
    /** The size of the hook being extracted: its bobber's (D348), where the line is tied on (D444). */
    @Unique
    private float gb$r12fBobber = 1.0F;

    @Inject(method = "getPlayerHandPos", at = @At("HEAD"))
    private void gb$r12fShift(Player owner, float swing, float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        HumanoidArm arm = FishingHookRenderer.getHoldingArm(owner);
        ItemStack rod = arm == owner.getMainArm() ? owner.getMainHandItem() : owner.getOffhandItem();
        boolean right = arm == HumanoidArm.RIGHT;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getCameraType().isFirstPerson() && owner == mc.player) {
            float q = ScaledItems.onLook(owner, rod, true, right);
            double aspect = mc.getWindow().getHeight() > 0 ? (double) mc.getWindow().getWidth() / mc.getWindow().getHeight() : 1.0D;
            gb$r12fFirst = ScaledFishingLine.firstPerson(ScaledItems.gulliverFirstPersonLook(owner), q, right ? 1.0D : -1.0D, aspect);
            gb$r12fThird = new double[3];
        } else {
            float q = ScaledItems.onLook(owner, rod, false, right);
            double yaw = Mth.lerp(partialTicks, owner.yBodyRotO, owner.yBodyRot) * (Math.PI / 180.0D);
            gb$r12fThird = ScaledFishingLine.thirdPerson(q, owner.getScale(), yaw);
            gb$r12fFirst = new double[2];
        }
    }

    /** Third person: vanilla's offset from the eye, the rod's part of it at the rod's drawn size (x, y, z). */
    @ModifyArg(method = "getPlayerHandPos", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"),
               index = 0)
    private double gb$r12fThirdX(double x) {
        return x + gb$r12fThird[0];
    }

    @ModifyArg(method = "getPlayerHandPos", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"),
               index = 1)
    private double gb$r12fThirdY(double y) {
        return y + gb$r12fThird[1];
    }

    @ModifyArg(method = "getPlayerHandPos", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"),
               index = 2)
    private double gb$r12fThirdZ(double z) {
        return z + gb$r12fThird[2];
    }

    /** First person: the point of the screen vanilla aims the line at, moved with the drawn rod tip (across, up). */
    @ModifyArg(method = "getPlayerHandPos",
               at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera$NearPlane;getPointOnPlane(FF)Lnet/minecraft/world/phys/Vec3;"),
               index = 0)
    private float gb$r12fFirstX(float x) {
        return (float) (x + gb$r12fFirst[0]);
    }

    @ModifyArg(method = "getPlayerHandPos",
               at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera$NearPlane;getPointOnPlane(FF)Lnet/minecraft/world/phys/Vec3;"),
               index = 1)
    private float gb$r12fFirstY(float y) {
        return (float) (y + gb$r12fFirst[1]);
    }

    // ---- the bobber end (D444): the line is tied on at the top of the bobber as it is drawn --------------------------

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/FishingHook;Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;F)V",
            at = @At("HEAD"))
    private void gb$r12fBobberSize(FishingHook hook, FishingHookRenderState state, float partialTicks, CallbackInfo ci) {
        gb$r12fBobber = ClientProjectiles.bobberScale(hook);
    }

    /** Vanilla measures the line from 0.25 above the hook, the top of a normal bobber: of a scaled one, at its size. */
    @ModifyArg(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/FishingHook;Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;F)V",
               at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"), index = 1)
    private double gb$r12fBobberTop(double y) {
        return y * gb$r12fBobber;
    }

    /** ... and draws it from there: its vertices are 0.25 above the hook, so the line is lowered by what that misses. */
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void gb$r12fLineAtBobber(FishingHookRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera,
                                     CallbackInfo ci) {
        float f = state instanceof ClientProjectiles.State s ? s.gb$r6pScale() : 1.0F;
        if (f != 1.0F) poseStack.translate(0.0F, ScaledFishingLine.BOBBER_TOP * (f - 1.0F), 0.0F);
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/FishingHook;Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;F)V",
            at = @At("TAIL"))
    private void gb$r12fProbe(FishingHook hook, FishingHookRenderState state, float partialTicks, CallbackInfo ci) {
        if (ItemCheck.ENABLED && hook.getPlayerOwner() != null)
            ItemCheck.fishingLine(hook.getPosition(partialTicks).add(state.lineOriginOffset).add(0.0D, ScaledFishingLine.BOBBER_TOP * gb$r12fBobber, 0.0D),
                    hook.getPlayerOwner().getEyePosition(partialTicks));
    }
}
//#endif
