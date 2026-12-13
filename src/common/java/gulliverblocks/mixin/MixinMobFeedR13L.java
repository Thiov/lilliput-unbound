package gulliverblocks.mixin;

import gulliverblocks.life.Feeding;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Food smaller than the animal does nothing (round 13, D515, {@code GB/life/Feeding}), on both sides. */
@Mixin(Mob.class)
public abstract class MixinMobFeedR13L {
    @Shadow
    protected abstract InteractionResult mobInteract(Player player, InteractionHand hand);

    @Redirect(method = "interact", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult gb$r13lFeed(Mob mob, Player player, InteractionHand hand) {
        return Feeding.refuses(mob, player.getItemInHand(hand)) ? InteractionResult.PASS : this.mobInteract(player, hand);
    }
}
