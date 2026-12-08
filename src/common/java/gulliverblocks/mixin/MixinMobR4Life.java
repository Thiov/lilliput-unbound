package gulliverblocks.mixin;

import gulliverblocks.life.LatticeLife;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Despawn distances per lattice (round 4, D191): a mob whose home is
 * lattice k measures its distance to the nearest player in lattice blocks
 * when vanilla decides whether it despawns.
 */
@Mixin(Mob.class)
public abstract class MixinMobR4Life {
    @ModifyVariable(method = "checkDespawn", at = @At("STORE"), ordinal = 0)
    private Entity gb$r4lDespawnPlayer(Entity found) {
        return LatticeLife.despawnPlayer((Mob) (Object) this, found);
    }

    @ModifyVariable(method = "checkDespawn", at = @At("STORE"), ordinal = 0)
    private double gb$r4lDespawnDistance(double distSqr) {
        return LatticeLife.despawnDistanceSqr((Mob) (Object) this, distSqr);
    }
}
