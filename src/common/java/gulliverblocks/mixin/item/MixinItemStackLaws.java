package gulliverblocks.mixin.item;

import gulliverblocks.item.Carrying;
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

/**
 * Use window and durability wear by the handling ratio (DESIGN.md 10.2, 12.1): an item too big to hold
 * (more than 8 times its user, D310, D311) is not used and the action bar says why. Eating time is
 * vanilla's at every holdable ratio (D310), so it has no hook any more.
 */
@Mixin(ItemStack.class)
public abstract class MixinItemStackLaws {
    //#if MC >= 1.21.2
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void gb$useWindow(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!ItemLaws.mayUse(player, (ItemStack) (Object) this, hand)) {
            Carrying.refusedUse(player, (ItemStack) (Object) this);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
    //#else
    //$$ @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    //$$ private void gb$useWindow(Level level, Player player, InteractionHand hand,
    //$$                           CallbackInfoReturnable<net.minecraft.world.InteractionResultHolder<ItemStack>> cir) {
    //$$     ItemStack self = (ItemStack) (Object) this;
    //$$     if (!ItemLaws.mayUse(player, self, hand)) {
    //$$         Carrying.refusedUse(player, self);
    //$$         cir.setReturnValue(net.minecraft.world.InteractionResultHolder.fail(self));
    //$$         return;
    //$$     }
    //$$     // before 1.21.2 wearables go on by their own use (no equippable component, MixinEquippableFitR6): armor only at your size (D313)
    //$$     if (net.minecraft.world.item.Equipable.get(self) != null && !ItemLaws.fits(player, self)) {
    //$$         Carrying.doesntFit(player, self);
    //$$         cir.setReturnValue(net.minecraft.world.InteractionResultHolder.fail(self));
    //$$     }
    //$$ }
    //#endif

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void gb$useOnWindow(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = context.getPlayer();
        if (player != null && !ItemLaws.mayUse(player, (ItemStack) (Object) this, context.getHand())) {
            Carrying.refusedUse(player, (ItemStack) (Object) this);
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    //#if NEOFORGE && MC >= 1.21.2
    // loader patch: NeoForge's own overload (the vanilla one only delegates to it)
    @Inject(method = "processDurabilityChange(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)I", at = @At("RETURN"), cancellable = true)
    private void gb$wear(int amount, ServerLevel level, LivingEntity user, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(ItemLaws.wear(user, (ItemStack) (Object) this, cir.getReturnValueI()));
    }
    //#elif NEOFORGE
    //$$ // before 1.21.2 the enchantments' durability change is hurtAndBreak's (NeoForge's overload takes any user; loader patch)
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
    //$$         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    //$$ private int gb$wear(ServerLevel level, ItemStack stack, int amount, int amountAgain, ServerLevel levelAgain, LivingEntity user,
    //$$                     java.util.function.Consumer<net.minecraft.world.item.Item> onBreak) {
    //$$     return ItemLaws.wear(user, stack, net.minecraft.world.item.enchantment.EnchantmentHelper.processDurabilityChange(level, stack, amount));
    //$$ }
    //#elif FORGE && MC >= 1.21.2
    //$$ // loader patch: Forge's own overload (the vanilla one only delegates to it)
    //$$ @Inject(method = "processDurabilityChange(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;ZLjava/util/function/Consumer;)I", at = @At("RETURN"), cancellable = true)
    //$$ private void gb$wear(int amount, ServerLevel level, net.minecraft.server.level.ServerPlayer user, boolean canBreak, java.util.function.Consumer<?> onBreak,
    //$$                      CallbackInfoReturnable<Integer> cir) {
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
    //#elif MC < 1.20.5
    //$$ /** Before 1.20.5 hurt(..) takes the enchantments off and adds the rest to the damage: the wear is what it adds (D474). */
    //$$ @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "hurt", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/item/ItemStack;getDamageValue()I", ordinal = 1), argsOnly = true, ordinal = 0)
    //$$ private int gb$wear(int amount, int hurt, net.minecraft.util.RandomSource random, net.minecraft.server.level.ServerPlayer user) {
    //$$     return ItemLaws.wear(user != null ? user : ItemLaws.wearUser(), (ItemStack) (Object) this, amount);
    //$$ }
    //$$
    //$$ /** Vanilla passes no user for mobs' equipment: remember it around the breaking overload. */
    //$$ @Inject(method = "hurtAndBreak", at = @At("HEAD"))
    //$$ private void gb$wearUserStart(int amount, LivingEntity owner, java.util.function.Consumer<?> onBreak, CallbackInfo ci) {
    //$$     ItemLaws.setWearUser(owner);
    //$$ }
    //$$
    //$$ @Inject(method = "hurtAndBreak", at = @At("RETURN"))
    //$$ private void gb$wearUserEnd(int amount, LivingEntity owner, java.util.function.Consumer<?> onBreak, CallbackInfo ci) {
    //$$     ItemLaws.setWearUser(null);
    //$$ }
    //#elif MC < 1.21.2
    //$$ // before 1.21.2 the enchantments' durability change is hurtAndBreak's
    //$$ @org.spongepowered.asm.mixin.injection.Redirect(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
    //$$         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    //$$ private int gb$wear(ServerLevel level, ItemStack stack, int amount, int amountAgain, ServerLevel levelAgain, net.minecraft.server.level.ServerPlayer user,
    //$$                     java.util.function.Consumer<net.minecraft.world.item.Item> onBreak) {
    //$$     LivingEntity u = user != null ? user : ItemLaws.wearUser();
    //$$     return ItemLaws.wear(u, stack, net.minecraft.world.item.enchantment.EnchantmentHelper.processDurabilityChange(level, stack, amount));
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
}
