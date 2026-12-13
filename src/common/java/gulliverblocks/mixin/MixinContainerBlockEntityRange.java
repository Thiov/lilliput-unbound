//#if MC >= 1.20.5
package gulliverblocks.mixin;

import gulliverblocks.hands.Hands;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Containers (chests, furnaces, hoppers, ...) in lattice levels check distance in frame units (DESIGN.md 9.5). */
@Mixin(BaseContainerBlockEntity.class)
public abstract class MixinContainerBlockEntityRange {
    @Inject(method = "stillValid", at = @At("HEAD"), cancellable = true)
    private void gb$latticeRange(Player player, CallbackInfoReturnable<Boolean> cir) {
        BaseContainerBlockEntity self = (BaseContainerBlockEntity) (Object) this;
        if (self.getLevel() == null) return;
        Boolean in = Hands.menuInRange(player, self.getLevel(), self.getBlockPos(), 4.0D);
        if (in != null) cir.setReturnValue(in && self.getLevel().getBlockEntity(self.getBlockPos()) == self);
    }
}
//#endif
