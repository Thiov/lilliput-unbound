package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Melee damage, attack cooldown and mining speed by the handling ratio (DESIGN.md 10.2, 9.2). */
@Mixin(Player.class)
public abstract class MixinPlayerItemLaws {
    @Inject(method = "getCurrentItemAttackStrengthDelay", at = @At("RETURN"), cancellable = true)
    private void gb$cooldown(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(ItemLaws.cooldown((Player) (Object) this, cir.getReturnValueF()));
    }

    //#if NEOFORGE
    // loader patch: NeoForge's own overload (the vanilla one only delegates to it)
    @Inject(method = "getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)F", at = @At("RETURN"), cancellable = true)
    private void gb$destroySpeed(BlockState state, net.minecraft.core.BlockPos pos, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(ItemLaws.destroySpeed((Player) (Object) this, state, cir.getReturnValueF()));
    }
    //#else
    //$$ @Inject(method = "getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;)F", at = @At("RETURN"), cancellable = true)
    //$$ private void gb$destroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
    //$$     cir.setReturnValue(ItemLaws.destroySpeed((Player) (Object) this, state, cir.getReturnValueF()));
    //$$ }
    //#endif

    /** The first store of the attack's base damage (the attribute value). */
    @ModifyVariable(method = "attack", at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private float gb$meleeDamage(float damage) {
        return ItemLaws.meleeDamage((Player) (Object) this, damage);
    }
}
