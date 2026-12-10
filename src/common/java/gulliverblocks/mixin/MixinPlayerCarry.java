package gulliverblocks.mixin;

import gulliverblocks.matter.Carry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player using an item on a mob (shearing): what it drops is carried at the player's scale when too big (D247). */
@Mixin(Player.class)
public abstract class MixinPlayerCarry {
    @Inject(method = "interactOn", at = @At("HEAD"))
    private void gb$r5CarryUseBegin(Entity entity, InteractionHand hand, Vec3 location, CallbackInfoReturnable<InteractionResult> cir) {
        Carry.begin((Player) (Object) this);
    }

    @Inject(method = "interactOn", at = @At("RETURN"))
    private void gb$r5CarryUseEnd(Entity entity, InteractionHand hand, Vec3 location, CallbackInfoReturnable<InteractionResult> cir) {
        Carry.end();
    }
}
