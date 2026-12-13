package gulliverblocks.mixin;

import gulliverblocks.life.BlockGoals;
import org.spongepowered.asm.mixin.Mixin;

/** A drowned's way to the beach stays in world units: it changes nothing there and compares its height with the sea level (D517). */
@Mixin(targets = "net.minecraft.world.entity.monster.zombie.Drowned$DrownedGoToBeachGoal")
public abstract class MixinDrownedBeachR13L implements BlockGoals.Unframed {
}
