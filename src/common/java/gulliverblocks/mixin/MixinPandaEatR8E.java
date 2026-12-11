package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A panda's eating sees no held item more than 8 times its size: it doesn't start, and stops (round 8, D392). */
@Mixin(Panda.class)
public abstract class MixinPandaEatR8E {
    @Redirect(method = "handleEating", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/animal/panda/Panda;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r8ePandaFood(Panda self, EquipmentSlot slot) {
        ItemStack held = self.getItemBySlot(slot);
        return MobGear.usable(self, held) ? held : ItemStack.EMPTY;
    }
}
