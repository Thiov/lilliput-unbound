package gulliverblocks.mixin;

import gulliverblocks.block.BigBlockEntity;
import gulliverblocks.block.MicroHostBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Container-backed menus (chest, furnace, barrel, hopper, shulker...)
 * validate with "is the block entity at my position still ME?". Guest
 * block entities hosted inside a scaled block fail that check because
 * the world position holds OUR host block entity. Recognize that case
 * so a 1/8-scale furnace's menu stays open.
 */
@Mixin(Container.class)
public interface MixinContainerStillValid {

    @Inject(method = "stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z",
            at = @At("RETURN"), cancellable = true)
    private static void gulliverblocks$guestStillValid(BlockEntity be, Player player, float range,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;
        Level level = be.getLevel();
        if (level == null || be.isRemoved()) return;
        BlockEntity real = level.getBlockEntity(be.getBlockPos());
        float allowance = range;
        boolean hosted = false;
        if (real instanceof MicroHostBlockEntity host && host.ownsGuest(be)) {
            hosted = true;
        } else if (real instanceof BigBlockEntity big && big.getGuest() == be) {
            hosted = true;
            allowance += big.edgeCells(); // guest lives at the master corner of a scale^3 structure
        }
        if (hosted && player.isWithinBlockInteractionRange(be.getBlockPos(), allowance)) {
            cir.setReturnValue(true);
        }
    }
}
