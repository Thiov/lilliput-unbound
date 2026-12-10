package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Melee damage and attack cooldown by the handling ratio (DESIGN.md 10.2); mining speed: MixinPlayerDestroySpeed. */
@Mixin(Player.class)
public abstract class MixinPlayerItemLaws {
    @Inject(method = "getCurrentItemAttackStrengthDelay", at = @At("RETURN"), cancellable = true)
    private void gb$cooldown(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(ItemLaws.cooldown((Player) (Object) this, cir.getReturnValueF()));
    }


    /** The first store of the attack's base damage (the attribute value). */
    @ModifyVariable(method = "attack", at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private float gb$meleeDamage(float damage) {
        return ItemLaws.meleeDamage((Player) (Object) this, damage);
    }
}
