package gulliverblocks.mixin;

import gulliverblocks.life.Feeding;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** An animal isn't lured by food too small for it (round 13, D515). */
@Mixin(TemptGoal.class)
public abstract class MixinTemptGoalR13L {
    //#if MC >= 1.21.10
    @Shadow @Final protected Mob mob;
    //#else
    //$$ @Shadow @Final protected net.minecraft.world.entity.PathfinderMob mob;
    //#endif

    @Redirect(method = "shouldFollow", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r13lMain(LivingEntity player) {
        return Feeding.lure(this.mob, player.getMainHandItem());
    }

    @Redirect(method = "shouldFollow", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack gb$r13lOff(LivingEntity player) {
        return Feeding.lure(this.mob, player.getOffhandItem());
    }
}
