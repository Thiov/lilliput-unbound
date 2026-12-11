package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The holding law for a skeleton whose bow changes size relative to it (round 8, D392; picking up is D316's
 * {@code MixinMobCarryR6}). Vanilla re-chooses a skeleton's
 * weapon goal when its hand changes (onEquipItem); the law's verdict also changes when the skeleton or its bow changes
 * size without the hand changing (Gulliver, a stamped stack): checked every 10 ticks, a changed verdict re-chooses.
 */
@Mixin(Mob.class)
public abstract class MixinMobHeldR8E {
    /** 0 unknown, 1 the main-hand bow is usable, 2 it is too big. */
    @Unique
    private byte gb$r8eBowVerdict;

    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void gb$r8eBowVerdict(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (!(self instanceof AbstractSkeleton skeleton) || self.tickCount % 10 != 0) return;
        ItemStack held = self.getMainHandItem();
        if (!(held.getItem() instanceof BowItem)) {
            gb$r8eBowVerdict = 0;
            return;
        }
        byte now = MobGear.usable(self, held) ? (byte) 1 : (byte) 2;
        if (gb$r8eBowVerdict != 0 && gb$r8eBowVerdict != now) skeleton.reassessWeaponGoal();
        gb$r8eBowVerdict = now;
    }
}
