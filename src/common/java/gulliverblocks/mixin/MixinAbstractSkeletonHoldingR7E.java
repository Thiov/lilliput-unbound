package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A skeleton whose bow is too big for it (more than 8 times its size) fights in melee, as without a bow (round 7, D376). */
@Mixin(AbstractSkeleton.class)
public abstract class MixinAbstractSkeletonHoldingR7E {
    @Redirect(method = "reassessWeaponGoal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/skeleton/AbstractSkeleton;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r7eUsableBow(AbstractSkeleton self, InteractionHand hand) {
        ItemStack held = self.getItemInHand(hand);
        return MobGear.usable(self, held) ? held : ItemStack.EMPTY;
    }
}
