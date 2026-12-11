package gulliverblocks.mixin.item;

import gulliverblocks.item.Carrying;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player can't pick up an item more than 8 times its size (D316): it stays on the ground for a bigger body. */
@Mixin(ItemEntity.class)
public abstract class MixinItemEntityCarryR6 {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void gb$r6iPickUp(Player player, CallbackInfo ci) {
        if (!player.level().isClientSide() && !Carrying.mayPickUp(player, (ItemEntity) (Object) this)) ci.cancel();
    }
}
