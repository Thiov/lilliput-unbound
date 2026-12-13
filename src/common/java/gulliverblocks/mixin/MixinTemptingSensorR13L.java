package gulliverblocks.mixin;

import gulliverblocks.life.Feeding;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.sensing.TemptingSensor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@code MixinTemptGoalR13L} for animals with a brain; the sensor's hand check doesn't know its animal in every version. */
@Mixin(TemptingSensor.class)
public abstract class MixinTemptingSensorR13L {
    @Unique private @Nullable PathfinderMob gb$r13lBody;

    @Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;)V", at = @At("HEAD"))
    private void gb$r13lSensing(ServerLevel level, PathfinderMob body, CallbackInfo ci) {
        this.gb$r13lBody = body;
    }

    @Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/PathfinderMob;)V", at = @At("RETURN"))
    private void gb$r13lSensed(ServerLevel level, PathfinderMob body, CallbackInfo ci) {
        this.gb$r13lBody = null;
    }

    @Redirect(method = "playerHoldingTemptation", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r13lSeenMain(Player player) {
        ItemStack held = player.getMainHandItem();
        return this.gb$r13lBody == null ? held : Feeding.lure(this.gb$r13lBody, held);
    }

    @Redirect(method = "playerHoldingTemptation", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r13lSeenOff(Player player) {
        ItemStack held = player.getOffhandItem();
        return this.gb$r13lBody == null ? held : Feeding.lure(this.gb$r13lBody, held);
    }
}
