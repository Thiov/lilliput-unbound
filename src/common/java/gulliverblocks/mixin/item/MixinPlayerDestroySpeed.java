package gulliverblocks.mixin.item;

import gulliverblocks.item.ItemLaws;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mining speed by the ratio law (DESIGN.md 9.2): s_tool / s_block, where
 * s_tool is the body's size for bare hands. With Gulliver installed the law
 * replaces Gulliver's own "speed x size" (D244), the same factor for bare
 * hands but blind to item and block scales. On Fabric both mods hook the
 * return of {@code getDestroySpeed} and the first to set the value ends the
 * method, so this mixin is applied first (priority 900, before Gulliver's
 * default 1000); on NeoForge Gulliver uses the BreakSpeed event, which
 * GulliverBlocksNeoForge undoes before this hook applies the law.
 */
@Mixin(value = Player.class, priority = 900)
public abstract class MixinPlayerDestroySpeed {
    //#if NEOFORGE || FORGE
    // loader patch: NeoForge's own overload (the vanilla one only delegates to it)
    //#if MC >= 1.21.2 || FORGE && MC >= 1.20.5
    @Inject(method = "getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)F", at = @At("RETURN"), cancellable = true)
    //#elif FORGE
    //$$ @Inject(method = "getDigSpeed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)F", at = @At("RETURN"), cancellable = true, remap = false)
    //#else
    //$$ @Inject(method = "getDigSpeed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)F", at = @At("RETURN"), cancellable = true)
    //#endif
    private void gb$destroySpeed(BlockState state, net.minecraft.core.BlockPos pos, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(ItemLaws.destroySpeed((Player) (Object) this, state, cir.getReturnValueF()));
    }
    //#else
    //$$ @Inject(method = "getDestroySpeed(Lnet/minecraft/world/level/block/state/BlockState;)F", at = @At("RETURN"), cancellable = true)
    //$$ private void gb$destroySpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
    //$$     cir.setReturnValue(ItemLaws.destroySpeed((Player) (Object) this, state, cir.getReturnValueF()));
    //$$ }
    //#endif
}
