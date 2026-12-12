package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import gulliverblocks.lattice.LatticeLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.ShearsDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A lattice dispenser with shears shears a world body in front of it (D353); the wool is the body's own. */
@Mixin(ShearsDispenseItemBehavior.class)
public abstract class MixinShearsSightR6B {
    //#if MC >= 1.21.2
    @Inject(method = "tryShearEntity", at = @At("HEAD"), cancellable = true)
    private static void gb$r6bShear(ServerLevel level, BlockPos pos, ItemStack tool, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ // before 1.21.2 only living bodies are sheared (NeoForge passes the tool)
    //$$ @Inject(method = "tryShearLivingEntity", at = @At("HEAD"), cancellable = true)
    //#if NEOFORGE
    //$$ private static void gb$r6bShear(ServerLevel level, BlockPos pos, ItemStack tool, CallbackInfoReturnable<Boolean> cir) {
    //#else
    //$$ private static void gb$r6bShear(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
    //$$     ItemStack tool = ItemStack.EMPTY;
    //#endif
    //#endif
        if (level instanceof LatticeLevel l) cir.setReturnValue(Sight.shear(l, pos, tool));
    }
}
