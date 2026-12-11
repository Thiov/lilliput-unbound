package gulliverblocks.mixin.family;

import gulliverblocks.family.Sight;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** A lattice hopper sucks in the world's item entities of its own scale above it (D352, DESIGN.md 8.2, 12.3). */
@Mixin(HopperBlockEntity.class)
public abstract class MixinHopperSightR6B {
    @Inject(method = "getItemsAtAndAbove", at = @At("HEAD"))
    private static void gb$r6bLook(Level level, Hopper hopper, CallbackInfoReturnable<List<ItemEntity>> cir) {
        Sight.openItems(level);
    }

    @Inject(method = "getItemsAtAndAbove", at = @At("RETURN"))
    private static void gb$r6bDone(Level level, Hopper hopper, CallbackInfoReturnable<List<ItemEntity>> cir) {
        Sight.close(level);
    }
}
