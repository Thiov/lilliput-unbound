package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use window, durability wear and eating time by the handling ratio (DESIGN.md 10.2, 10.3, 12.1). */
@Mixin(ItemStack.class)
public abstract class MixinItemStackLaws {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void gb$useWindow(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!ItemLaws.mayUse(player, (ItemStack) (Object) this, hand)) cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void gb$useOnWindow(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = context.getPlayer();
        if (player != null && !ItemLaws.mayUse(player, (ItemStack) (Object) this, context.getHand())) cir.setReturnValue(InteractionResult.FAIL);
    }

    //#if NEOFORGE
    // loader patch: NeoForge's own overload (the vanilla one only delegates to it)
    @Inject(method = "processDurabilityChange(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)I", at = @At("RETURN"), cancellable = true)
    private void gb$wear(int amount, ServerLevel level, LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ItemLaws.wear(user, (ItemStack) (Object) this, cir.getReturnValueI()));
    }
    //#else
    //$$ @Inject(method = "processDurabilityChange(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;)I", at = @At("RETURN"), cancellable = true)
    //$$ private void gb$wear(int amount, ServerLevel level, net.minecraft.server.level.ServerPlayer user, CallbackInfoReturnable<Integer> cir) {
    //$$     LivingEntity u = user != null ? user : ItemLaws.wearUser();
    //$$     cir.setReturnValue(ItemLaws.wear(u, (ItemStack) (Object) this, cir.getReturnValueI()));
    //$$ }
    //$$
    //$$ /** Vanilla passes no user for mobs' equipment: remember it around the slot overload. */
    //$$ @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V", at = @At("HEAD"))
    //$$ private void gb$wearUserStart(int amount, LivingEntity owner, EquipmentSlot slot, CallbackInfo ci) {
    //$$     ItemLaws.setWearUser(owner);
    //$$ }
    //$$
    //$$ @Inject(method = "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V", at = @At("RETURN"))
    //$$ private void gb$wearUserEnd(int amount, LivingEntity owner, EquipmentSlot slot, CallbackInfo ci) {
    //$$     ItemLaws.setWearUser(null);
    //$$ }
    //#endif

    @Inject(method = "getUseDuration", at = @At("RETURN"), cancellable = true)
    private void gb$eatTime(LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ItemLaws.useDuration(user, (ItemStack) (Object) this, cir.getReturnValueI()));
    }
}
