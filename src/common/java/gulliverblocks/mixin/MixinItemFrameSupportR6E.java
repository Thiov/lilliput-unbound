package gulliverblocks.mixin;

import gulliverblocks.matter.Hanging;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** An item frame hangs on a marker that stands for a solid block (a 1/8 frame on a normal wall, D342). */
@Mixin(ItemFrame.class)
public abstract class MixinItemFrameSupportR6E {
    @Redirect(method = "survives", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;isSolid()Z"))
    private boolean gb$r6eMarkerWall(BlockState state) {
        HangingEntity self = (HangingEntity) (Object) this;
        BlockPos wall = self.getPos().relative(self.getDirection().getOpposite());
        return Hanging.solid(self.level(), wall, state);
    }
}
