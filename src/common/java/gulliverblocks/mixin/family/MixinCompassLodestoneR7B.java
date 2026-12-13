//#if MC >= 1.20.5
package gulliverblocks.mixin.family;

import gulliverblocks.family.Targets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CompassItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A compass linked to a lattice lodestone points at the lodestone's place in the world (D369). */
@Mixin(CompassItem.class)
public abstract class MixinCompassLodestoneR7B {
    @Redirect(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/GlobalPos;of(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/GlobalPos;"))
    private GlobalPos gb$r7bLodestone(ResourceKey<Level> dimension, BlockPos pos, UseOnContext context) {
        return Targets.lodestone(context.getLevel(), dimension, pos);
    }
}
//#endif
