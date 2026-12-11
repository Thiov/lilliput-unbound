package gulliverblocks.mixin.projectile;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Self-test (round 6 projectiles, D348): a fish on the hook without waiting for one. */
@Mixin(FishingHook.class)
public interface FishingHookAccessorR6P {
    @Accessor("nibble")
    void gb$r6pSetNibble(int nibble);
}
