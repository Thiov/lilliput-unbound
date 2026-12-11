package gulliverblocks.mixin.family;

import gulliverblocks.family.Insertion;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A filled bucket or bottle a lattice block puts into the player's hand is matter of its lattice (D366). */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityHandedR7B {
    @Inject(method = "setItemInHand", at = @At("HEAD"))
    private void gb$r7bSetItemInHand(InteractionHand hand, ItemStack stack, CallbackInfo ci) {
        if ((Object) this instanceof Player p) Insertion.handed(p, stack);
    }
}
