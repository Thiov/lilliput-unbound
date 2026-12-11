package gulliverblocks.mixin;

import gulliverblocks.item.Boundary;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A scaled container vehicle (chest boat, chest or hopper minecart) keeps its items without the scale component, as
 * a lattice block entity does (12.3, D341): they leave it stamped with its home lattice when it breaks.
 */
@Mixin(Containers.class)
public abstract class MixinScaledContainerDropsR6E {
    @Inject(method = "dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/Container;)V", at = @At("HEAD"))
    private static void gb$r6eStampContents(Level level, Entity entity, Container container, CallbackInfo ci) {
        Integer k = Boundary.latticeOf(container);
        if (k == null || k == 0 || level.isClientSide()) return;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) container.setItem(i, Boundary.out(k, stack));
        }
    }
}
