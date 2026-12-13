package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A held item too big to hold (more than 8 times its holder, D310) is inert in a player's hands (D311): an
 * attack is the fist's (no enchantments, damage bonus, wear or on-hit effects: the weapon is empty), it
 * gives no drops a hand couldn't (mining speed: {@code ItemLaws.destroySpeed}), and it is used on no entity
 * (shears, buckets, leads, name tags, food for breeding).
 */
@Mixin(Player.class)
public abstract class MixinPlayerTooBigR6 {
    //#if MC >= 1.20.5
    @Inject(method = "getWeaponItem", at = @At("RETURN"), cancellable = true)
    private void gb$r6iWeapon(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack weapon = cir.getReturnValue();
        if (weapon != null && !weapon.isEmpty() && !ItemLaws.canHold((Player) (Object) this, weapon)) cir.setReturnValue(ItemStack.EMPTY);
    }
    //#endif

    @Inject(method = "hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z", at = @At("HEAD"), cancellable = true)
    private void gb$r6iDrops(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        if (!ItemLaws.canHold(self, self.getMainHandItem())) cir.setReturnValue(!state.requiresCorrectToolForDrops());
    }

    // Not a HEAD cancel: interactOn is bracketed by Carry.begin/end (MixinPlayerCarry), whose end a cancel would skip.
    //#if MC >= 26.1
    @Redirect(method = "interactOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$r6iInteract(Entity entity, Player player, InteractionHand hand, Vec3 location) {
        if (!ItemLaws.canHold(player, player.getItemInHand(hand))) return InteractionResult.PASS;
        return entity.interact(player, hand, location);
    }
    //#else
    //$$ @Redirect(method = "interactOn", at = @At(value = "INVOKE",
    //$$         target = "Lnet/minecraft/world/entity/Entity;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    //$$ private InteractionResult gb$r6iInteract(Entity entity, Player player, InteractionHand hand) {
    //$$     if (!ItemLaws.canHold(player, player.getItemInHand(hand))) return InteractionResult.PASS;
    //$$     return entity.interact(player, hand);
    //$$ }
    //#endif

    @Redirect(method = "interactOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;interactLivingEntity(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$r6iInteractItem(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!ItemLaws.canHold(player, stack)) return InteractionResult.PASS;
        return stack.interactLivingEntity(player, target, hand);
    }
}
