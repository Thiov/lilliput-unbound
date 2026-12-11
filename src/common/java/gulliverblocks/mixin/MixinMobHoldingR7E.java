package gulliverblocks.mixin;

import gulliverblocks.matter.MobGear;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A mob's melee attack with an item too big for it does the fist's damage: the attribute without the item's modifiers (round 7, D376). */
@Mixin(Mob.class)
public abstract class MixinMobHoldingR7E {
    @ModifyVariable(method = "doHurtTarget", at = @At(value = "STORE", ordinal = 0), ordinal = 0)
    private float gb$r7eFistDamage(float damage) {
        return MobGear.meleeDamage((Mob) (Object) this, damage);
    }
}
