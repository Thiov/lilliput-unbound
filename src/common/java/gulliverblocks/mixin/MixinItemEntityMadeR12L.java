package gulliverblocks.mixin;

import gulliverblocks.matter.DropVelocity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An item entity made while a dropper is at work remembers the dropper's size (round 12, D436): its spawn speed counts from it. */
@Mixin(ItemEntity.class)
public abstract class MixinItemEntityMadeR12L {
    @Inject(method = "<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V", at = @At("TAIL"))
    private void gb$r12lMade(EntityType<? extends ItemEntity> type, Level level, CallbackInfo ci) {
        DropVelocity.made((ItemEntity) (Object) this);
    }
}
